import './public-site.css'
import Hero from '../../components/home/Hero'
import Faq from '../../components/home/Faq'
import Needs from '../../components/home/Needs'

const Home = () => {
  return (
    <div className="public-site-page">
      <Hero/>
      <Needs />
      <Faq/>
      
    </div>
  )
}

export default Home

