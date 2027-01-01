import { Users, Workflow, BarChart3, Bot, ShieldCheck, CheckCircle2 } from 'lucide-react';

const NEEDS = [
  {
    icon: Users,
    title: 'Unified lead intelligence',
    description: 'Every lead scored, enriched and routed automatically to the right owner in seconds.',
  },
  {
    icon: Workflow,
    title: 'Pipeline that moves itself',
    description: 'Drag-and-drop kanban with inline editing, stage totals and deal risk signals.',
  },
  {
    icon: BarChart3,
    title: 'Revenue analytics',
    description: 'Lead growth, forecast and campaign ROI in dashboards your board actually reads.',
  },
  {
    icon: Bot,
    title: 'AI copilot',
    description: 'Draft follow-ups, summarise calls and surface next best action inside the record.',
  },
  {
    icon: ShieldCheck,
    title: 'Enterprise ready',
    description: 'SSO, granular roles, audit trails and regional data residency out of the box.',
  },
  {
    icon: CheckCircle2,
    title: 'Live in days',
    description: 'Guided imports and prebuilt playbooks get your team productive in under a week.',
  },
];

const Needs = () => {
  return (
    <section className="public-enter-delay bg-background px-4 py-14 sm:px-6 sm:py-20">
      <div className="mx-auto max-w-7xl">
        <div className="max-w-2xl">
          <h2 className="text-3xl font-bold tracking-tight text-foreground sm:text-4xl">
          Everything a revenue team needs
          </h2>
          <p className="mt-3 leading-6 text-muted-foreground">
          One system of record for pipeline, marketing performance and AI-assisted execution.
          </p>
        </div>

        <div className="mt-8 grid gap-4 sm:mt-10 sm:grid-cols-2 sm:gap-5 lg:grid-cols-3">
          {NEEDS.map(({ icon: Icon, title, description }) => (
            <div
              key={title}
              className="surface-card flex h-full gap-4 p-5 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-elevated sm:p-6"
            >
              <div className="flex size-11 shrink-0 items-center justify-center rounded-xl gradient-primary sm:size-12">
                <Icon className="size-5 text-primary-foreground sm:size-6" aria-hidden="true" />
              </div>
              <div className="min-w-0">
                <h3 className="font-bold text-foreground">{title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-muted-foreground">{description}</p>
              </div>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
};

export default Needs;
