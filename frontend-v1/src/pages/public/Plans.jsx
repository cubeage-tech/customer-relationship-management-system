import './public-site.css'
import Pricing from "../../components/plans/Pricing"
import FAQ from "../../components/plans/FAQ"
import Features from "../../components/plans/Features"

const Plans = () => {
  return (
    <div className="public-site-page page-canvas">
        <Pricing />
        <Features />
        <FAQ />
    </div>
  )
}

export default Plans