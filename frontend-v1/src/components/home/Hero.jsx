import { Link } from 'react-router-dom';
import { Sparkles } from 'lucide-react';
import RoutePath from '../../core/constants/routes.constant';

/** Sample pipeline preview shown on the marketing hero — mirrors real Opportunity stages. */
const PIPELINE_PREVIEW = [
  { account: 'Northwind Group', stage: 'Negotiation', amount: '$84,500', progress: 85 },
  { account: 'Vertex Labs', stage: 'Proposal', amount: '$52,000', progress: 60 },
  { account: 'Halden Retail', stage: 'Qualified', amount: '$31,200', progress: 35 },
  { account: 'Orbit Health', stage: 'Discovery', amount: '$18,900', progress: 15 },
];

const STATS = [
  { value: '38%', label: 'Higher win rate' },
  { value: '6.2h', label: 'Saved per rep weekly' },
  { value: '2,400+', label: 'Revenue teams' },
  { value: '99.98%', label: 'Uptime' },
];

const Hero = () => {
  return (
    <section className="public-enter relative overflow-hidden bg-background">
      {/* soft ambient backdrop */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute -top-40 right-[-10%] h-[520px] w-[520px] rounded-full bg-primary/10 blur-3xl"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute -bottom-32 left-[-10%] h-[420px] w-[420px] rounded-full bg-primary/5 blur-3xl"
      />

      <div className="relative mx-auto grid w-full max-w-7xl items-center gap-12 px-4 py-14 sm:px-6 sm:py-20 lg:grid-cols-[minmax(0,1.05fr)_minmax(20rem,0.95fr)] lg:gap-16 lg:py-24">
        {/* Left — message */}
        <div className="min-w-0">
          <span className="inline-flex items-center gap-2 rounded-full border border-primary/20 bg-primary/5 px-3 py-1 text-xs font-semibold tracking-wide text-primary uppercase">
            <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
            AI-Native CRM
          </span>

          <h1 className="mt-6 max-w-2xl text-4xl font-bold leading-[1.08] tracking-tight text-[#0F172A] sm:text-5xl xl:text-6xl">
            The CRM that closes the loop between marketing and revenue
          </h1>

          <p className="mt-5 max-w-xl text-base leading-7 text-[#6B7280] sm:mt-6 sm:text-lg sm:leading-8">
            SmartCRM AI brings leads, pipeline, campaigns and AI recommendations into one spacious workspace — so your team spends time selling, not updating records.
          </p>

          <div className="mt-7 flex flex-wrap items-center gap-3 sm:mt-8 sm:gap-4">
            <Link
              to={RoutePath.PLANS}
              className="inline-flex min-h-12 items-center justify-center gap-2 rounded-xl bg-primary px-5 py-3 font-semibold text-white shadow-sm shadow-indigo-600/20 transition-colors hover:bg-primary/90 sm:px-6"
            >
              See plans
            </Link>
            <Link
              to={RoutePath.CONTACT}
              className="inline-flex min-h-12 items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white px-5 py-3 font-semibold text-[#0F172A] transition-colors hover:bg-slate-50 sm:px-6"
            >
              Book a demo
            </Link>
          </div>

          <dl className="mt-10 grid max-w-xl grid-cols-2 gap-x-5 gap-y-5 sm:mt-12 sm:grid-cols-4 sm:gap-6">
            {STATS.map((stat) => (
              <div key={stat.label}>
                <dt className="sr-only">{stat.label}</dt>
                <dd className="text-2xl font-bold text-[#0F172A] sm:text-[1.7rem]">{stat.value}</dd>
                <p className="mt-1 max-w-28 text-xs leading-snug text-[#6B7280]">{stat.label}</p>
              </div>
            ))}
          </dl>
        </div>

        {/* Right — live pipeline snapshot */}
        <div className="public-enter-delay relative min-w-0">
          <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-elevated sm:p-6">
            <p className="text-xs font-semibold uppercase tracking-wide text-[#6B7280]">
              Pipeline snapshot
            </p>

            <ul className="mt-5 space-y-4">
              {PIPELINE_PREVIEW.map((deal) => (
                <li
                  key={deal.account}
                  className="rounded-xl border border-slate-100 p-4 transition-colors hover:border-primary/20 hover:bg-primary/5"
                >
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <p className="font-semibold text-[#0F172A]">{deal.account}</p>
                      <p className="text-xs text-[#6B7280] mt-0.5">{deal.stage}</p>
                    </div>
                    <p className="font-semibold text-primary whitespace-nowrap">
                      {deal.amount}
                    </p>
                  </div>
                  <div className="mt-3 h-1.5 w-full overflow-hidden rounded-full bg-slate-100">
                    <div
                      className="h-full rounded-full bg-gradient-to-r from-indigo-600 to-indigo-400"
                      style={{ width: `${deal.progress}%` }}
                    />
                  </div>
                </li>
              ))}
            </ul>
          </div>
        </div>
      </div>
    </section>
  );
};

export default Hero;