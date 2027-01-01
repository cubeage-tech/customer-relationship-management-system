import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ShieldCheck } from 'lucide-react';
import Button from '../common/Button';
import MergeDialog from './MergeDialog';
import RoutePath from '../../core/constants/routes.constant';
import { apiErrorMessage } from '../../core/utils/apiError';
import {
  dismissDuplicateContacts, dismissDuplicateCustomers, findDuplicateContacts, findDuplicateCustomers, getDataQuality,
} from '../../core/services/ai.service';

const LEVEL = { likely: 'bg-red-50 text-red-700', possible: 'bg-amber-50 text-amber-800' };
const TABS = [['customers', 'Duplicate customers'], ['contacts', 'Duplicate contacts'], ['problems', 'Wrong or missing data']];
const RECORD = { customer: 'Customer', contact: 'Contact', lead: 'Lead' };
const customerUrl = (id) => RoutePath.EDIT_CUSTOMER.replace(':id', id);

const Side = ({ s }) => (
  <span className="min-w-0">
    <Link to={customerUrl(s.customerId ?? s.id)} className="font-medium text-primary hover:underline">{s.name}</Link>
    <span className="block text-xs text-slate-500">
      {s.customerId ? [s.designation, s.customerName].filter(Boolean).join(' · ')
        : `${s.ownerName || 'No owner'} · added ${new Date(s.createdAt).toLocaleDateString()}`}
    </span>
  </span>
);

/** FR-AI-9.1 / 9.2: pairs that are probably the same company or person, likeliest first, with the reasons. */
const Pairs = ({ type, pairs, canMerge, onDismiss, onMerge }) => (
  <ul className="divide-y divide-slate-100 text-sm">
    {pairs.map((p) => (
      <li key={`${p.first.id}-${p.second.id}`} className="py-2">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="grid min-w-56 flex-1 gap-2 sm:grid-cols-2"><Side s={p.first} /><Side s={p.second} /></div>
          <div className="flex items-center gap-3">
            <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${LEVEL[p.level]}`}>{p.level === 'likely' ? 'Likely' : 'Possible'} · {Math.round(p.score * 100)}%</span>
            <button type="button" className="text-xs text-slate-600 hover:underline" onClick={() => onDismiss(p)}>Not a duplicate</button>
            {canMerge && (type === 'customers' || p.sameCustomer) && <Button size="sm" variant="outline" onClick={() => onMerge(p)}>Compare and merge</Button>}
          </div>
        </div>
        <p className="mt-1 text-xs text-slate-500">
          {p.reasons.join(' · ')}{type === 'contacts' && !p.sameCustomer && ' · At two customers: if they are one company, merge the customers first'}
        </p>
      </li>
    ))}
  </ul>
);

/** FR-AI-9.3: what looks wrong or is missing, each with a link to the record to correct it. */
const Problems = ({ data }) => (
  <>
    <p className="text-sm text-slate-600">
      {data.recordsWithIssues} of {data.recordsChecked} records need attention: {data.incorrect} wrong and {data.incomplete} missing value(s).
      {data.truncated && ` The first ${data.items.length} are shown — correct these and check again.`}
    </p>
    <ul className="mt-1 divide-y divide-slate-100 text-sm">
      {data.items.map((i) => (
        <li key={`${i.recordType}-${i.recordId}-${i.field}`} className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1 py-2">
          <span className="min-w-0">
            <Link to={i.recordType === 'lead' ? `${RoutePath.LEADS}/${i.recordId}` : customerUrl(i.customerId)} className="font-medium text-primary hover:underline">{i.recordName}</Link>
            <span className="ml-2 text-xs text-slate-500">{RECORD[i.recordType]} · {i.ownerName || 'No owner'}</span>
          </span>
          <span className={`break-all text-xs ${i.kind === 'incorrect' ? 'text-red-700' : 'text-amber-800'}`}>{i.problem}{i.value && i.field !== 'name' ? `: ${i.value}` : ''}</span>
        </li>
      ))}
    </ul>
  </>
);

/**
 * FR-AI-9: on the customer list, on request — duplicate customers and contact persons, records with wrong
 * or missing data, and (for those who may, `canMerge`) a guided merge. `onChanged` runs after a merge.
 */
const DataQuality = ({ canMerge, onChanged }) => {
  const [tab, setTab] = useState('customers');
  const [results, setResults] = useState({});
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [merging, setMerging] = useState(null);
  const shown = results[tab];

  const check = async () => {
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const [customers, contacts, problems] = await Promise.all([findDuplicateCustomers(), findDuplicateContacts(), getDataQuality()]);
      setResults({ customers, contacts, problems });
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not check the data. Try again in a moment.'));
    } finally {
      setBusy(false);
    }
  };

  const dismiss = async (p) => {
    setError('');
    try {
      await (tab === 'customers' ? dismissDuplicateCustomers : dismissDuplicateContacts)(p.first.id, p.second.id);
      setResults((r) => ({ ...r, [tab]: r[tab].filter((x) => x !== p) }));
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not save that. Try again in a moment.'));
    }
  };

  const merged = async (res) => {
    setMerging(null);
    await check(); // other pairs may have involved the record that is gone
    setMessage(`“${res.mergedName}” was merged into “${res.keptName}”.`);
    onChanged?.();
  };

  const count = (key) => (key === 'problems' ? results.problems?.recordsWithIssues : results[key]?.length);

  return (
    <section className="mb-4 rounded-lg border border-slate-200 bg-white p-4" aria-labelledby="data-quality-title">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id="data-quality-title" className="flex items-center gap-2 text-sm font-semibold text-slate-900"><ShieldCheck size={16} aria-hidden="true" /> Data quality</h2>
        <Button size="sm" variant="outline" disabled={busy} onClick={check}>{busy ? 'Checking…' : shown ? 'Check again' : 'Check for duplicates and errors'}</Button>
      </div>
      {error && <p className="mt-2 text-sm text-red-600" role="alert">{error}</p>}
      {message && <p className="mt-2 text-sm text-emerald-700" role="status">{message}</p>}
      {shown && (
        <>
          <div className="mt-3 flex flex-wrap gap-2" role="group" aria-label="What to show">
            {TABS.map(([key, label]) => (
              <button key={key} type="button" aria-pressed={tab === key} onClick={() => setTab(key)}
                className={`rounded-full border px-3 py-1 text-xs ${tab === key ? 'border-primary bg-primary/5 text-primary' : 'border-slate-200 text-slate-600 hover:border-primary/50'}`}>
                {label} ({count(key)})
              </button>
            ))}
          </div>
          <div className="mt-2">
            {count(tab) === 0 && <p className="text-sm text-slate-500">Nothing found among the records you can see.</p>}
            {count(tab) > 0 && (tab === 'problems' ? <Problems data={shown} />
              : <Pairs type={tab} pairs={shown} canMerge={canMerge} onDismiss={dismiss} onMerge={setMerging} />)}
          </div>
        </>
      )}
      {merging && <MergeDialog type={tab} firstId={merging.first.id} secondId={merging.second.id} onClose={() => setMerging(null)} onMerged={merged} />}
    </section>
  );
};

export default DataQuality;
