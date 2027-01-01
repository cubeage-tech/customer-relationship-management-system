const milestones = [
  {
    year: '2021',
    description: 'Founded after years of watching reps fight their CRM.',
  },
  {
    year: '2023',
    description: 'Launched AI lead scoring; crossed 500 revenue teams.',
  },
  {
    year: '2025',
    description: 'Shipped the AI copilot and unified marketing analytics.',
  },
  {
    year: '2026',
    description: '2,400+ teams across 34 countries run on SmartCRM AI.',
  },
]

const Journey = () => {
  return (
    <section className="public-enter-delay bg-transparent px-4 py-12 sm:px-6 sm:py-16">
      <div className="mx-auto grid max-w-7xl gap-8 lg:grid-cols-[minmax(0,0.8fr)_minmax(0,1.2fr)] lg:gap-20">
        <div>
          <h2 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl lg:text-4xl">
            Our journey
          </h2>
          <p className="mt-3 max-w-md text-base leading-6 text-slate-500">
            From a two-person prototype to an enterprise suite.
          </p>
        </div>

        <ol className="relative border-l border-slate-200 pl-5 sm:pl-7">
          {milestones.map(({ year, description }) => (
            <li key={year} className="relative pb-7 last:pb-0 sm:pb-8">
              <span className="gradient-primary absolute -left-[28px] top-0 size-3.5 rounded-full ring-4 ring-[#f8f9fc] sm:-left-[35px]" />
              <p className="text-sm font-bold text-primary">{year}</p>
              <p className="mt-2 text-[15px] leading-6 text-slate-500">
                {description}
              </p>
            </li>
          ))}
        </ol>
      </div>
    </section>
  )
}

export default Journey