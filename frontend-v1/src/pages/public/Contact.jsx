import { useState } from 'react';
import { Clock3, Mail, MapPin, Phone, Sparkles } from 'lucide-react';
import './public-site.css';

const enquiryTypes = ['Book a demo', 'Pricing & plans', 'Technical support', 'Partnerships'];

const contactDetails = [
  { label: 'Email', value: 'hello@smartcrm.ai', href: 'mailto:hello@smartcrm.ai', icon: Mail },
  { label: 'Phone', value: '+1 (415) 555-0148', href: 'tel:+14155550148', icon: Phone },
  { label: 'HQ', value: '440 Market St, San Francisco', icon: MapPin },
  { label: 'Response time', value: 'Within 1 business day', icon: Clock3 },
];

const Contact = () => {
  const [activeEnquiry, setActiveEnquiry] = useState(enquiryTypes[0]);
  const isPricingEnquiry = activeEnquiry === 'Pricing & plans';
  const isSupportEnquiry = activeEnquiry === 'Technical support';
  const isPartnershipEnquiry = activeEnquiry === 'Partnerships';

  return (
    <section className="public-site-page page-canvas public-enter overflow-hidden px-4 py-12 sm:px-6 sm:py-16 lg:py-20">
      <div className="mx-auto max-w-7xl">
        <div className="max-w-[760px]">
          <div className="inline-flex items-center gap-2 rounded-full border border-primary/20 bg-primary/5 px-3 py-1 text-[11px] font-bold uppercase tracking-[0.18em] text-primary">
            <Sparkles size={14} strokeWidth={2.5} />
            Contact us
          </div>
          <h1 className="mt-6 max-w-full text-3xl font-bold leading-[1.08] tracking-tight text-slate-950 sm:text-5xl lg:text-[3.5rem]">
            Let&apos;s talk about your revenue stack
          </h1>
          <p className="mt-4 max-w-2xl text-base leading-7 text-slate-500 sm:text-[17px]">
            Tell us a little about your team and we&apos;ll tailor a walkthrough around your pipeline.
          </p>
        </div>

        <div className="mt-8 grid min-w-0 gap-4 lg:mt-10 lg:grid-cols-[minmax(0,1.35fr)_minmax(18rem,0.85fr)] lg:gap-5">
          <form className="surface-card min-w-0 p-4 sm:p-6 lg:p-7" aria-label="Contact enquiry form">
            <div className="flex flex-wrap gap-2">
              {enquiryTypes.map((type) => (
                <button
                  key={type}
                  type="button"
                  onClick={() => setActiveEnquiry(type)}
                  aria-pressed={activeEnquiry === type}
                  className={`min-h-10 rounded-full border px-3 py-2 text-xs transition-colors sm:px-3 ${
                    activeEnquiry === type
                      ? 'border-primary/50 bg-primary/5 font-medium text-primary'
                      : 'border-slate-200 bg-white text-slate-500 hover:border-primary/20 hover:text-primary/80'
                  }`}
                >
                  {type}
                </button>
              ))}
            </div>

            <div className="mt-5 grid min-w-0 gap-4 sm:grid-cols-2">
              <label className="min-w-0 text-xs font-semibold text-slate-700">
                Full name
                <input
                  className="mt-2 block min-h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-3 text-sm font-normal text-slate-700 outline-none transition-[border-color,box-shadow] duration-200 placeholder:text-slate-400 focus:border-primary/50 focus:ring-2 focus:ring-primary/20"
                  placeholder="John Doe"
                  type="text"
                />
              </label>
              <label className="min-w-0 text-xs font-semibold text-slate-700">
                Work email
                <input
                  className="mt-2 block min-h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-3 text-sm font-normal text-slate-700 outline-none transition-[border-color,box-shadow] duration-200 placeholder:text-slate-400 focus:border-primary/50 focus:ring-2 focus:ring-primary/20"
                  placeholder="john@company.com"
                  type="email"
                />
              </label>
              <label className="min-w-0 text-xs font-semibold text-slate-700">
                Company{isSupportEnquiry ? ' (optional)' : ''}
                <input
                  className="mt-2 block min-h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-3 text-sm font-normal text-slate-700 outline-none transition-[border-color,box-shadow] duration-200 placeholder:text-slate-400 focus:border-primary/50 focus:ring-2 focus:ring-primary/20"
                  placeholder={isSupportEnquiry ? 'Acme Inc. or Account / Org ID' : 'Acme Inc.'}
                  type="text"
                />
              </label>
              {isSupportEnquiry ? (
                <label className="min-w-0 text-xs font-semibold text-slate-700">
                  Plan
                  <select className="mt-2 block min-h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-3 text-sm font-normal text-slate-700 outline-none transition-[border-color,box-shadow] duration-200 focus:border-primary/50 focus:ring-2 focus:ring-primary/20" defaultValue="Starter">
                    <option>Starter</option>
                    <option>Growth</option>
                    <option>Scale</option>
                    <option>Enterprise</option>
                  </select>
                </label>
              ) : isPartnershipEnquiry ? (
                <label className="min-w-0 text-xs font-semibold text-slate-700">
                  Partnership type
                  <select className="mt-2 block min-h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-3 text-sm font-normal text-slate-700 outline-none transition-[border-color,box-shadow] duration-200 focus:border-primary/50 focus:ring-2 focus:ring-primary/20" defaultValue="Integration/Tech partner">
                    <option>Integration/Tech partner</option>
                    <option>Reseller</option>
                    <option>Agency</option>
                    <option>Referral</option>
                    <option>Other</option>
                  </select>
                </label>
              ) : (
                <label className="text-xs font-semibold text-slate-700">
                  Team size
                  <select className="mt-2 block min-h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-3 text-sm font-normal text-slate-700 outline-none transition-[border-color,box-shadow] duration-200 focus:border-primary/50 focus:ring-2 focus:ring-primary/20" defaultValue="11-50">
                    <option>1-10</option>
                    <option>11-50</option>
                    <option>51-200</option>
                    <option>201+</option>
                  </select>
                </label>
              )}
              {isSupportEnquiry && (
                <label className="text-xs font-semibold text-slate-700">
                  Priority/urgency
                  <select className="mt-2 block min-h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-3 text-sm font-normal text-slate-700 outline-none transition-[border-color,box-shadow] duration-200 focus:border-primary/50 focus:ring-2 focus:ring-primary/20" defaultValue="Normal">
                    <option>Low</option>
                    <option>Normal</option>
                    <option>High</option>
                    <option>Critical - production down</option>
                  </select>
                </label>
              )}
              {isPricingEnquiry && (
                <label className="min-w-0 text-xs font-semibold text-slate-700 sm:col-span-2">
                  Which plan are you interested in?
                  <select
                    className="mt-2 block min-h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-3 text-sm font-normal text-slate-700 outline-none transition-[border-color,box-shadow] duration-200 focus:border-primary/50 focus:ring-2 focus:ring-primary/20"
                    defaultValue="Not sure yet"
                  >
                    <option>Starter</option>
                    <option>Growth</option>
                    <option>Scale</option>
                    <option>Enterprise</option>
                    <option>Not sure yet</option>
                  </select>
                </label>
              )}
              {isPartnershipEnquiry && (
                <label className="min-w-0 text-xs font-semibold text-slate-700 sm:col-span-2">
                  Company website
                  <input
                    className="mt-2 block min-h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-3 text-sm font-normal text-slate-700 outline-none transition-[border-color,box-shadow] duration-200 placeholder:text-slate-400 focus:border-primary/50 focus:ring-2 focus:ring-primary/20"
                    placeholder="https://yourcompany.com"
                    type="url"
                  />
                </label>
              )}
            </div>

            <label className="mt-4 block min-w-0 text-xs font-semibold text-slate-700">
              {isSupportEnquiry
                ? 'Describe the issue'
                : isPricingEnquiry
                  ? 'Questions about pricing?'
                  : isPartnershipEnquiry
                    ? 'Tell us about the opportunity'
                  : 'How can we help?'}
              <textarea
                className="mt-2 block min-h-[108px] w-full resize-y rounded-xl border border-slate-200 bg-slate-50 px-3 py-3 text-sm font-normal leading-5 text-slate-700 outline-none transition-[border-color,box-shadow] duration-200 placeholder:text-slate-400 focus:border-primary/50 focus:ring-2 focus:ring-primary/20"
                placeholder={
                  isSupportEnquiry
                    ? "What's happening, when did it start, steps to reproduce..."
                    : isPricingEnquiry
                      ? 'Ask about billing, discounts, or plan limits...'
                      : isPartnershipEnquiry
                        ? 'What are you looking to build or offer together?'
                        : "We're a 30-person sales team moving off spreadsheets..."
                }
              />
            </label>

            <div className="mt-6 flex flex-wrap items-center gap-4">
              <button type="submit" className="gradient-primary rounded-xl px-5 py-3 text-xs font-semibold text-white shadow-glow">
                Send message
              </button>
              <span className="text-xs text-slate-400">No spam, ever.</span>
            </div>
          </form>

          <div className="space-y-4">
            <aside className="surface-card p-6">
              <h2 className="text-sm font-semibold text-slate-800">Reach us directly</h2>
              <div className="mt-5 space-y-4">
                {contactDetails.map(({ label, value, href, icon: Icon }) => (
                  <div key={label} className="flex min-w-0 items-center gap-3">
                    <span className="gradient-primary flex size-8 shrink-0 items-center justify-center rounded-full text-white shadow-glow">
                      <Icon size={16} strokeWidth={1.8} />
                    </span>
                    <div className="min-w-0">
                      <p className="text-[10px] uppercase tracking-wide text-slate-400">{label}</p>
                      {href ? (
                        <a href={href} className="break-words text-xs font-medium text-slate-700 underline-offset-4 hover:text-primary hover:underline">{value}</a>
                      ) : (
                        <p className="text-xs font-medium text-slate-700">{value}</p>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </aside>

            <aside className="surface-card p-6">
              <h2 className="text-sm font-semibold text-slate-800">Enterprise enquiries</h2>
              <p className="mt-2 text-xs leading-5 text-slate-500">
                Need SSO, data residency or a security review? Our enterprise team responds within 4 hours on business days.
              </p>
            </aside>
          </div>
        </div>
      </div>
    </section>
  );
};

export default Contact;
