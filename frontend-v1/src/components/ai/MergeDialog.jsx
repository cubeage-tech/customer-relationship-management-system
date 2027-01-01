import { useEffect, useRef, useState } from 'react';
import Button from '../common/Button';
import { apiErrorMessage } from '../../core/utils/apiError';
import { mergeRecords, previewMerge } from '../../core/services/ai.service';

/**
 * FR-AI-9.4: guided merge. Both records side by side: choose which one stays, and for every field that
 * differs whose value to keep. Shows what moves over before anything changes. `type`: customers | contacts.
 */
const MergeDialog = ({ type, firstId, secondId, onClose, onMerged }) => {
  const dialog = useRef(null);
  const [keepFirst, setKeepFirst] = useState(true);
  const [preview, setPreview] = useState(null);
  const [take, setTake] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const keepId = keepFirst ? firstId : secondId;
  const mergeId = keepFirst ? secondId : firstId;

  useEffect(() => {
    if (!dialog.current.open) dialog.current.showModal();
  }, []);

  useEffect(() => {
    let cancelled = false;
    previewMerge(type, keepId, mergeId)
      .then((p) => !cancelled && setPreview(p))
      .catch((err) => !cancelled && setError(apiErrorMessage(err, 'Could not compare these records.')));
    return () => {
      cancelled = true;
    };
  }, [type, keepId, mergeId]);

  const swap = () => {
    setPreview(null);
    setTake([]);
    setError('');
    setKeepFirst((v) => !v);
  };

  const choose = (field, other) => setTake((list) => (other ? [...list.filter((f) => f !== field), field] : list.filter((f) => f !== field)));

  const merge = async () => {
    setBusy(true);
    setError('');
    try {
      onMerged(await mergeRecords(type, { keepId, mergeId, takeFromOther: take }));
    } catch (err) {
      setError(apiErrorMessage(err, 'Could not merge these records. Nothing was changed.'));
      setBusy(false);
    }
  };

  const option = (f, other) => {
    const value = other ? f.other : f.kept;
    if (!value) return <span className="text-slate-400">—</span>;
    if (f.same) return <span className="break-words text-slate-700">{value}</span>;
    if (f.filled) return <span className="break-words text-slate-700">{value} <span className="text-xs text-emerald-700">(will be added)</span></span>;
    if (!f.other) return <span className="break-words text-slate-700">{value}</span>;
    return (
      <label className="flex items-start gap-2">
        <input type="radio" name={`merge-${f.field}`} className="mt-1" checked={take.includes(f.field) === other} onChange={() => choose(f.field, other)} />
        <span className="min-w-0 break-words text-slate-800">{value}</span>
      </label>
    );
  };

  return (
    <dialog ref={dialog} aria-labelledby="merge-title" onCancel={(e) => busy && e.preventDefault()} onClose={onClose}
      className="m-auto w-[min(44rem,calc(100vw-2rem))] max-h-[calc(100vh-2rem)] overflow-y-auto rounded-lg border border-slate-200 bg-white p-5 shadow-xl backdrop:bg-slate-900/40">
      <h2 id="merge-title" className="text-base font-semibold text-slate-900">{type === 'customers' ? 'Merge two customers' : 'Merge two contact persons'}</h2>
      {!preview && !error && <p className="mt-4 text-sm text-slate-500" role="status">Comparing…</p>}
      {preview && (
        <>
          <table className="mt-4 w-full table-fixed text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 align-bottom">
                <th scope="col" className="w-24 py-2 pr-2 font-medium text-slate-500 sm:w-32">Field</th>
                <th scope="col" className="py-2 pr-3 font-semibold text-slate-900">Stays: {preview.keptName}</th>
                <th scope="col" className="py-2 font-semibold text-slate-900">Goes: {preview.mergedName}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {preview.fields.filter((f) => f.kept || f.other).map((f) => (
                <tr key={f.field} className="align-top">
                  <th scope="row" className="py-2 pr-2 font-normal text-slate-500">{f.label}</th>
                  <td className="py-2 pr-3">{option(f, false)}</td>
                  <td className="py-2">{option(f, true)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <button type="button" className="mt-2 text-sm text-primary hover:underline" disabled={busy} onClick={swap}>Keep the other one instead</button>
          {preview.moves.length > 0 && (
            <p className="mt-3 text-sm text-slate-700">Moves to {preview.keptName}: {preview.moves.map((m) => `${m.count} ${m.what}`).join(', ')}.</p>
          )}
          {preview.notes.length > 0 && (
            <ul className="mt-3 list-disc space-y-1 pl-5 text-sm text-slate-600">{preview.notes.map((n) => <li key={n}>{n}</li>)}</ul>
          )}
          <p className="mt-3 text-sm font-medium text-slate-900">“{preview.mergedName}” is then deleted. This can’t be undone.</p>
        </>
      )}
      {error && <p className="mt-3 text-sm text-red-600" role="alert">{error}</p>}
      <div className="mt-5 flex justify-end gap-2">
        <Button size="sm" variant="outline" disabled={busy} onClick={() => dialog.current?.close()}>Cancel</Button>
        <Button size="sm" variant="destructive" disabled={busy || !preview} onClick={merge}>{busy ? 'Merging…' : 'Merge records'}</Button>
      </div>
    </dialog>
  );
};

export default MergeDialog;
