import { useState, useEffect } from 'react';
import { Check, Sparkles, Loader2 } from 'lucide-react';
import ApiService from '../../core/services/api.service';

const planConfigs = {
  starter: {
    title: 'Starter',
    description: 'For small teams getting organised',
    features: ['Up to 3 seats', '2,000 contacts', 'Pipeline & tasks', 'Email sync', '500 AI credits'],
    highlight: false,
  },
  business: {
    title: 'Business',
    description: 'Most popular for scaling sales teams',
    features: ['Up to 25 seats', '50,000 contacts', 'AI lead scoring', 'Campaign analytics', '5,000 AI credits'],
    highlight: true,
  },
  enterprise: {
    title: 'Enterprise',
    description: 'Security, residency and dedicated support',
    features: ['SSO & SCIM', 'Data residency', 'Audit logs', 'Dedicated CSM', 'Custom AI credits'],
    highlight: false,
  },
};

const defaultPlans = {
  starter: { monthly: 1500, annual: 1200, currency: 'INR' },
  business: { monthly: 3900, annual: 3100, currency: 'INR' },
  enterprise: { monthly: 7100, annual: 6300, currency: 'INR' },
};

const normalizePlanPrices = (planItems = []) => {
  const normalized = {};

  planItems.forEach((item) => {
    const planKey = String(item.plan || '').toLowerCase();
    normalized[planKey] = {
      monthly: Number(item.monthlyPrice ?? 0),
      annual: Number(item.annualPrice ?? 0),
      currency: item.currency || 'INR',
    };
  });

  return normalized;
};

const Pricing = () => {
  const [isAnnual, setIsAnnual] = useState(false);
  const [prices, setPrices] = useState(defaultPlans);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const fetchPrices = async () => {
      try {
        const response = await ApiService.listPlanPrices();
        const normalized = normalizePlanPrices(response || []);

        if (Object.keys(normalized).length > 0) {
          setPrices({ ...defaultPlans, ...normalized });
        } else {
          setPrices(defaultPlans);
        }
      } catch (error) {
        console.error('Failed to fetch prices from backend, using fallbacks:', error);
        setPrices(defaultPlans);
      } finally {
        setLoading(false);
      }
    };

    fetchPrices();
  }, []);

  if (loading) {
    return (
      <div className="public-enter flex min-h-[24rem] w-full flex-col items-center justify-center gap-4 px-4">
        <Loader2 className="size-8 animate-spin text-primary" aria-hidden="true" />
        <p className="font-medium text-slate-500" role="status">Loading pricing options...</p>
      </div>
    );
  }

  const planOrder = ['starter', 'business', 'enterprise'];

  return (
    <section className="public-enter w-full">
      <div className="mx-auto w-full max-w-7xl px-4 py-12 sm:px-6 sm:py-16 lg:py-20">
      <div className="mb-9 flex flex-col items-center text-center md:mb-11 md:items-start md:text-left">
        <div className="mb-5 inline-flex items-center gap-2 rounded-full border border-primary/20 bg-primary/5 px-3 py-1.5 text-xs font-semibold text-primary">
          <Sparkles size={14} />
          PLANS & PRICING
        </div>
        <h1 className="mb-3 text-3xl font-bold tracking-tight text-slate-900 sm:text-4xl md:text-5xl">Simple per-seat pricing</h1>
        <p className="mb-7 max-w-2xl text-base leading-7 text-slate-500 sm:text-lg">
          Billed {isAnnual ? 'annually' : 'monthly'} per user. Every plan includes the dashboard, pipeline and unlimited reporting history.
        </p>

        <div className="flex items-center gap-1 self-center rounded-xl border border-slate-200 bg-slate-50 p-1.5 md:self-start" role="group" aria-label="Billing period">
          <button
            type="button"
            aria-pressed={!isAnnual}
            onClick={() => setIsAnnual(false)}
            className={`min-h-10 rounded-lg px-4 py-2 text-sm font-medium transition-all sm:px-5 ${!isAnnual ? 'border border-slate-200/50 bg-white text-slate-900 shadow-[0_2px_8px_-4px_rgba(0,0,0,0.1)]' : 'text-slate-500 hover:text-slate-900'}`}
          >
            Monthly
          </button>
          <button
            type="button"
            aria-pressed={isAnnual}
            onClick={() => setIsAnnual(true)}
            className={`flex min-h-10 items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition-all sm:px-5 ${isAnnual ? 'border border-slate-200/50 bg-white text-slate-900 shadow-[0_2px_8px_-4px_rgba(0,0,0,0.1)]' : 'text-slate-500 hover:text-slate-900'}`}
          >
            Annually <span className="rounded-md bg-emerald-100 px-2 py-0.5 text-[10px] font-bold tracking-wide text-emerald-700">SAVE 20%</span>
          </button>
        </div>
      </div>

      <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3 lg:gap-5">
        {planOrder.map((planKey) => {
          const plan = planConfigs[planKey];
          const planPrice = prices[planKey] || { monthly: 0, annual: 0, currency: 'INR' };
          const value = isAnnual ? planPrice.annual : planPrice.monthly;
          const hasPrice = Number(value) > 0;

          return (
            <div
              key={planKey}
              className={`relative flex h-full flex-col rounded-2xl border bg-white p-5 shadow-[0_2px_10px_-4px_rgba(0,0,0,0.05)] transition-all duration-200 hover:-translate-y-0.5 hover:shadow-elevated sm:p-6 ${
                plan.highlight
                  ? 'border-primary/20 shadow-[0_8px_30px_-12px_rgba(99,102,241,0.2)] hover:border-primary/50'
                  : 'border-slate-200 hover:border-primary/20'
              }`}
            >
              {plan.highlight && (
                <div className="absolute -top-3 left-5 rounded-full bg-primary px-3 py-1 text-[10px] font-bold uppercase tracking-wider text-white sm:left-6">
                  Most Popular
                </div>
              )}

              <h2 className="mb-2 mt-2 text-lg font-semibold text-slate-900">{plan.title}</h2>

              <div className="mb-4 flex flex-wrap items-end gap-x-1">
                <span className="text-3xl font-bold tracking-tight text-slate-900 sm:text-4xl">
                  {hasPrice ? `₹${Number(value).toLocaleString('en-IN')}` : 'Custom'}
                </span>
                {hasPrice && <span className="pb-1 text-sm font-medium text-slate-500">/user/mo</span>}
              </div>

              <p className="mb-6 min-h-10 text-sm leading-5 text-slate-500">{plan.description}</p>

              <ul className="mb-8 flex-1 space-y-3 sm:space-y-4">
                {plan.features.map((feature, index) => (
                  <li key={`${planKey}-${index}`} className="flex items-start gap-3 text-sm leading-5 text-slate-600">
                    <Check size={16} className="mt-0.5 shrink-0 text-emerald-500" aria-hidden="true" />
                    {feature}
                  </li>
                ))}
              </ul>

              <button
                type="button"
                className={`w-full py-2.5 px-4 rounded-xl font-medium transition-colors ${
                  plan.highlight
                    ? 'bg-primary hover:bg-primary/90 text-white'
                    : 'border border-slate-200 text-slate-900 hover:border-primary hover:bg-primary/5 hover:text-primary/80'
                }`}
              >
                {planKey === 'enterprise' ? 'Contact sales' : 'Buy now'}
              </button>
            </div>
          );
        })}
      </div>
    </div>
    </section>
  );
};

export default Pricing;