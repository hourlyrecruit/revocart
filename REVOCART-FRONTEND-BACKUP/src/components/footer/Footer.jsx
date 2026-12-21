import '../common/UIPrimitives.css';
import './Footer.css';
import React,{useEffect,useState} from 'react';
import {Link} from 'react-router-dom';
import {ShoppingCart,Recycle,Youtube,Twitter,Instagram,Linkedin,Github,Phone,Mail,MapPin} from 'lucide-react';
import BrandLogo from '../common/BrandLogo.jsx';
import {loadCategories} from '../../services/marketplaceService.js';

export default function Footer(){
 const year=new Date().getFullYear();
 const [categories,setCategories]=useState([]);
 useEffect(()=>{loadCategories().then(setCategories).catch(()=>{});},[]);
 return <footer className="site-footer-full">
  <div className="footer-top">
   <div className="container footer-grid">
    {/* Brand */}
    <div className="footer-brand">
     <BrandLogo/>
     <p className="footer-tagline">A trusted marketplace to buy, sell and repair electronics. Quality-checked devices at great value for a more sustainable future.</p>
     <div className="footer-social">
      <a href="https://youtube.com" aria-label="YouTube" target="_blank" rel="noopener noreferrer"><Youtube size={18}/></a>
      <a href="https://twitter.com" aria-label="Twitter" target="_blank" rel="noopener noreferrer"><Twitter size={18}/></a>
      <a href="https://instagram.com" aria-label="Instagram" target="_blank" rel="noopener noreferrer"><Instagram size={18}/></a>
      <a href="https://linkedin.com" aria-label="LinkedIn" target="_blank" rel="noopener noreferrer"><Linkedin size={18}/></a>
      <a href="https://github.com" aria-label="GitHub" target="_blank" rel="noopener noreferrer"><Github size={18}/></a>
     </div>
    </div>
    {/* Shop */}
    <div className="footer-col">
     <h4>Shop</h4>
     <ul>
      {categories.map(c=><li key={c}><Link to={'/products?category='+encodeURIComponent(c)}>{c}</Link></li>)}
      <li><Link to="/products?kind=REFURBISHED">Refurbished</Link></li>
     </ul>
    </div>
    {/* Sell */}
    <div className="footer-col">
     <h4>Sell</h4>
     <ul>
      <li><Link to="/seller">Sell Your Gadget</Link></li>
      <li><Link to="/price">Pricing Guide</Link></li>
      <li><Link to="/seller">Seller Portal</Link></li>
      <li><Link to="/kyc">Partner With Us</Link></li>
      <li><Link to="/repair">Repair Service</Link></li>
      <li><Link to="/stores">Find A Store</Link></li>
     </ul>
    </div>
    {/* Help */}
    <div className="footer-col">
     <h4>Help &amp; Support</h4>
     <ul>
      <li><Link to="/support">Contact Us</Link></li>
      <li><Link to="/support">FAQs</Link></li>
      <li><Link to="/delivery">Track Order</Link></li>
      <li><Link to="/returns">Returns &amp; Refunds</Link></li>
      <li><Link to="/warranty">Warranty Claims</Link></li>
     </ul>
    </div>
    {/* About */}
    <div className="footer-col">
     <h4>About RevoCart</h4>
     <ul>
      <li><Link to="/">About Us</Link></li>
      <li><Link to="/">How It Works</Link></li>
      <li><Link to="/">Sustainability</Link></li>
      <li><Link to="/">Careers</Link></li>
     </ul>
     <h4 style={{marginTop:'18px'}}>Policies</h4>
     <ul>
      <li><Link to="/">Privacy Policy</Link></li>
      <li><Link to="/">Terms of Service</Link></li>
      <li><Link to="/seller">Seller Policy</Link></li>
      <li><Link to="/returns">Refund Policy</Link></li>
     </ul>
    </div>
    {/* Download */}
    <div className="footer-col footer-app">
     <h4>Download Our App</h4>
     <p>Get the best deals straight to your phone.</p>
     <div className="footer-app-badges">
      <a href="#app" className="app-badge">
       <span>🛒</span>
       <div><small>Get it on</small><strong>Google Play</strong></div>
      </a>
      <a href="#app" className="app-badge">
       <span>🍎</span>
       <div><small>Download on the</small><strong>App Store</strong></div>
      </a>
     </div>
     <div className="footer-contact">
      <div><Phone size={14}/><span>Support: Mon–Sat 9am–6pm</span></div>
      <div><Mail size={14}/><span>help@revocart.in</span></div>
      <div><MapPin size={14}/><span>Bengaluru, India</span></div>
     </div>
    </div>
   </div>
  </div>
  <div className="footer-bottom">
   <div className="container footer-bottom-inner">
    <span>© {year} RevoCart. All Rights Reserved.</span>
    <div className="footer-bottom-links">
     <Link to="/">Privacy Policy</Link>
     <Link to="/">Terms of Service</Link>
     <Link to="/seller">Seller Policy</Link>
     <Link to="/returns">Refund Policy</Link>
    </div>
    <span className="footer-made">Made with <span className="footer-heart">♥</span> for sustainable tech</span>
   </div>
  </div>
 </footer>;
}
