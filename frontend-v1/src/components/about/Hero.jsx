import { Compass, Heart, Rocket, Target } from 'lucide-react';

const principles = [
  {
    title: 'Clarity over clutter',
    description: 'Every screen answers one question fast.',
    icon: Target,
  },
  {
    title: 'Speed is a feature',
    description: 'Sub-second interactions, everywhere.',
    icon: Rocket,
  },
  {
    title: 'Built with customers',
    description: 'Shipped weekly from real rep feedback.',
    icon: Heart,
  },
  {
    title: 'Trust by default',
    description: 'Transparent AI, auditable data, no lock-in.',
    icon: Compass,
  },
];

const Hero = () => {
  return (
    <section className="public-enter bg-transparent px-4 py-12 sm:px-6 sm:py-16 lg:py-20">
      <div className="mx-auto grid max-w-7xl items-center gap-10 lg:grid-cols-[minmax(0,1.05fr)_minmax(0,0.95fr)] lg:gap-14">
        <div className="max-w-[760px]">
          <div className="inline-flex items-center gap-2 rounded-full border border-primary/20 bg-primary/5 px-3 py-1 text-[11px] font-bold uppercase tracking-[0.18em] text-primary">
            <Compass size={14} strokeWidth={2.5} />
            About us
          </div>
          <h1 className="mt-6 max-w-[740px] text-4xl font-bold leading-[1.08] tracking-tight text-slate-950 sm:text-5xl lg:text-[3.5rem]">
            We build revenue software that respects the people using it
          </h1>
          <p className="mt-5 max-w-[710px] text-base leading-7 text-slate-500 sm:mt-6 sm:text-[17px]">
            SmartCRM AI started with a simple frustration: CRMs were built for
            reporting, not for selling. We rebuilt the category around the daily
            rhythm of a revenue team - fast capture, clear pipeline, and AI that
            does the admin nobody wants.
          </p>
        </div>

        <div className="grid gap-3 sm:grid-cols-2 sm:gap-4">
          {principles.map(({ title, description, icon: Icon }) => (
            <article
              key={title}
              className="surface-card flex min-h-[150px] gap-4 p-5 transition-transform duration-200 hover:-translate-y-0.5 sm:min-h-[168px] sm:flex-col sm:p-5"
            >
              <div className="gradient-primary shadow-glow flex size-10 shrink-0 items-center justify-center rounded-xl text-white sm:size-11">
                <Icon size={21} strokeWidth={1.8} />
              </div>
              <div>
                <h2 className="text-base font-semibold text-slate-800">{title}</h2>
                <p className="mt-2 text-sm leading-5 text-slate-500">{description}</p>
              </div>
            </article>
          ))}
        </div>
      </div>
    </section>
  );
};

export default Hero;
