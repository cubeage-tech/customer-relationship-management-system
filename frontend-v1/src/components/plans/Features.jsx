import { Check, Minus } from 'lucide-react';

const PLAN_COLUMNS = [
  { key: 'starter', label: 'Starter' },
  { key: 'growth', label: 'Growth' },
  { key: 'scale', label: 'Scale' },
  { key: 'enterprise', label: 'Enterprise' },
];

const Features = () => {
  const features = [
    {
      name: 'Drag-and-drop pipeline',
      starter: true,
      growth: true,
      scale: true,
      enterprise: true
    },
    {
      name: 'AI lead scoring',
      starter: false,
      growth: true,
      scale: true,
      enterprise: true
    },
    {
      name: 'Marketing ROI dashboards',
      starter: false,
      growth: true,
      scale: true,
      enterprise: true
    },
    {
      name: 'Workflow automation',
      starter: false,
      growth: false,
      scale: true,
      enterprise: true
    },
    {
      name: 'Revenue forecasting',
      starter: false,
      growth: false,
      scale: true,
      enterprise: true
    },
    {
      name: 'SSO & audit logs',
      starter: false,
      growth: false,
      scale: false,
      enterprise: true
    }
  ];

  const renderIcon = (included) => {
    return included ? (
      <Check size={18} className="text-emerald-500" aria-hidden="true" />
    ) : (
      <Minus size={18} className="text-slate-300" aria-hidden="true" />
    );
  };

  return (
    <section className="public-enter w-full px-4 py-8 sm:px-6 sm:py-10">
      <div className="mx-auto w-full max-w-7xl">
      <h2 className="mb-6 text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">Compare features</h2>
      
      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-[0_2px_10px_-4px_rgba(0,0,0,0.05)]" role="table" aria-label="Feature comparison">
        <div className="hidden grid-cols-[minmax(0,2fr)_repeat(4,minmax(0,1fr))] border-b border-slate-100 px-6 py-4 text-[11px] font-bold tracking-wider text-slate-500 md:grid" role="row">
          <div role="columnheader">FEATURE</div>
          {PLAN_COLUMNS.map(({ key, label }) => <div key={key} className="text-center" role="columnheader">{label.toUpperCase()}</div>)}
        </div>
        
        <div>
          {features.map((feature, idx) => (
            <div
              key={feature.name}
              className={`grid grid-cols-2 gap-x-5 gap-y-3 px-4 py-4 text-sm md:grid-cols-[minmax(0,2fr)_repeat(4,minmax(0,1fr))] md:items-center md:px-6 md:py-5 ${
                idx !== features.length - 1 ? 'border-b border-slate-100' : ''
              }`}
              role="row"
            >
              <div className="col-span-2 font-medium leading-5 text-slate-700 md:col-span-1" role="rowheader">{feature.name}</div>
              {PLAN_COLUMNS.map(({ key, label }) => (
                <div key={key} className="flex min-w-0 items-center justify-between gap-2 md:justify-center" role="cell">
                  <span className="text-xs font-medium text-slate-500 md:sr-only">{label}</span>
                  <span className="flex items-center justify-center">
                    <span className="sr-only">{feature[key] ? 'Included' : 'Not included'} in {label}</span>
                    {renderIcon(feature[key])}
                  </span>
                </div>
              ))}
            </div>
          ))}
        </div>
      </div>
      </div>
    </section>
  );
};

export default Features;