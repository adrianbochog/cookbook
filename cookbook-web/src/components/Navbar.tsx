import { Link } from 'react-router-dom'
import { motion, useMotionValueEvent, useScroll } from 'framer-motion'
import { useState } from 'react'

const Navbar = () => {
  const { scrollY } = useScroll()
  const [hidden, setHidden] = useState(false)
  const [scrolled, setScrolled] = useState(false)

  useMotionValueEvent(scrollY, 'change', (current) => {
    const prev = scrollY.getPrevious() ?? 0
    setScrolled(current > 20)
    // Hide on scroll down past 80px, reveal on scroll up
    setHidden(current > prev && current > 80)
  })

  return (
    <motion.nav
      animate={{ y: hidden ? -72 : 0 }}
      transition={{ duration: 0.3, ease: [0.25, 0.46, 0.45, 0.94] }}
      className={`sticky top-0 z-50 h-[60px] flex items-center justify-between px-8 border-b transition-all duration-300 ${
        scrolled
          ? 'bg-white/80 backdrop-blur-md border-white/30 shadow-sm'
          : 'bg-white border-stone-200'
      }`}
    >
      <Link
        to="/recipes"
        className="text-lg font-bold text-stone-900 no-underline tracking-tight hover:text-orange-600 transition-colors duration-200"
      >
        🍳 ReciMe
      </Link>
      <motion.div whileHover={{ scale: 1.03 }} whileTap={{ scale: 0.97 }}>
        <Link
          to="/recipes/new"
          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-orange-600 text-white text-sm font-medium no-underline hover:bg-orange-700 transition-colors duration-200"
        >
          + New Recipe
        </Link>
      </motion.div>
    </motion.nav>
  )
}

export default Navbar
