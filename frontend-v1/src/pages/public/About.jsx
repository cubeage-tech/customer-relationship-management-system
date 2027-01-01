import './public-site.css'
import Hero from '../../components/about/Hero'
import Journey from '../../components/about/Journey'
import Leadership from '../../components/about/Leadership'

const About = () => {
  return (
    <div className="public-site-page page-canvas">
      <Hero />
      <Journey />
      <Leadership />
    </div>
  )
}

export default About
