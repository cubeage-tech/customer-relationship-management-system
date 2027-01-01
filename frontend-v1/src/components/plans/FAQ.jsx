const FAQ = () => {
  const faqs = [
    {
      question: "Can I change plans later?",
      answer: "Yes — upgrade or downgrade anytime, billing is prorated to the day."
    },
    {
      question: "What are AI credits?",
      answer: "Credits power scoring, summaries and drafting. Unused credits roll over one month."
    },
    {
      question: "Is there a free trial?",
      answer: "Every plan includes a 14-day trial with full feature access and no credit card."
    }
  ];

  return (
    <section className="public-enter-delay w-full px-4 pb-14 pt-8 sm:px-6 sm:pb-20">
      <div className="mx-auto max-w-7xl">
      <h2 className="mb-6 text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">Pricing FAQ</h2>
      
      <div className="grid gap-4 md:grid-cols-3 md:gap-5">
        {faqs.map((faq) => (
          <article key={faq.question} className="surface-card h-full p-5 sm:p-6">
            <h3 className="mb-3 font-semibold text-slate-900">{faq.question}</h3>
            <p className="text-sm leading-relaxed text-slate-500">{faq.answer}</p>
          </article>
        ))}
      </div>
      </div>
    </section>
  );
};

export default FAQ;