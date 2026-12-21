import React,{useEffect,useRef,useState} from 'react';
import {Link,useLocation,useNavigate,useSearchParams} from 'react-router-dom';
import {ArrowRight,ArrowUp,ChevronLeft,ChevronRight,ShieldCheck,BadgeCheck,Recycle,Globe,Leaf,Heart,Check,Star,Wrench,MapPin,Tag,IndianRupee,Video,Sparkles,Truck,Lock,Headphones,RefreshCw,ShoppingCart,Smartphone,Laptop} from 'lucide-react';
import Header from '../../../components/header/Header.jsx';
import Footer from '../../../components/footer/Footer.jsx';
import GadgetArt from '../../../components/common/GadgetArt.jsx';
import {commerceApi} from '../../../services/commerceService.js';
import {marketApi} from '../../../services/marketplaceService.js';
import {useAuth} from '../../../hooks/useAuth.js';
import {useCart} from '../../../hooks/useCart.js';
import {money,dateText} from '../../../constants/commerceData.js';
import FlashDeals from '../../offers/components/FlashDeals.jsx';
import HeroCarousel from '../components/HeroCarousel.jsx';
import ProductPrice from '../components/ProductPrice.jsx';
import ProductCard from '../components/ProductCard.jsx';
import ConditionBadge from '../components/ConditionBadge.jsx';
import './LandingPage.css';

const CATEGORY_ART={Mobiles:'phone',Smartphones:'phone',Laptops:'laptop',Cameras:'camera',Gaming:'console',Headphones:'headphones',Audio:'headphones',Tablets:'tablet',Smartwatches:'watch',Accessories:'earbuds'};
const CATEGORY_ORDER=['Smartphones','Mobiles','Laptops','Tablets','Smartwatches','Audio','Headphones','Cameras','Gaming','Accessories'];
const PRICE_CHIPS=[5000,10000,25000,50000];
const KIND_CHIPS=[['NEW','New'],['USED','Used'],['REFURBISHED','Refurbished']];
const WHY_ITEMS=[[ShieldCheck,'Quality Checked','Every listing is reviewed by our team.'],[IndianRupee,'Transparent Pricing','Clear prices and condition on every gadget.'],[Lock,'Secure Payments','Safe checkout with multiple payment methods.'],[Truck,'Order Tracking','Follow your order from packed to delivered.'],[Headphones,'Customer Support','Help when you need it.'],[Recycle,'Sustainable Shopping','Reuse gadgets and reduce e-waste.']];
const STEPS=[[1,'Buy','Find and purchase quality gadgets'],[2,'Sell','List your old device and get a fair price'],[3,'Reuse','Give quality electronics a second life']];
const GUIDES=[['Choose a Refurbished Smartphone','Key things to check before buying','/products?kind=REFURBISHED',Smartphone],['Used Laptop Buying Guide','A complete checklist for a safe buy','/products?category=Laptops',Laptop],['New vs Used vs Refurbished','Which one is right for you?','/products',Recycle]];

export default function LandingPage(){
 const [products,setProducts]=useState([]),[reviews,setReviews]=useState([]),[error,setError]=useState(''),[notice,setNotice]=useState(''),[loading,setLoading]=useState(true);
 const [params,setParams]=useSearchParams(),location=useLocation(),nav=useNavigate(),cart=useCart();
 const [showTop,setShowTop]=useState(false);
 const [email,setEmail]=useState(''),[subscribed,setSubscribed]=useState(false),[nlError,setNlError]=useState('');
 const accessoriesRef=useRef(null),reviewsRef=useRef(null);
 useEffect(()=>{const onScroll=()=>setShowTop((window.scrollY||0)>520);onScroll();window.addEventListener('scroll',onScroll,{passive:true});return()=>window.removeEventListener('scroll',onScroll);},[]);
 const {user}=useAuth(),[saved,setSaved]=useState([]);
 useEffect(()=>{marketApi.wishlist(user).then(r=>setSaved(Array.isArray(r)?r:[])).catch(()=>{});},[user?.id]);

 const wish=async p=>{if(!user){nav('/login',{state:{from:'/'}});return;}try{await marketApi.toggleWishlist(user,p.id);const ids=await marketApi.wishlist(user);setSaved(ids);setNotice('Wishlist Updated');}catch(e){setError(e.message);}};
 const rawCategory=params.get('category')||'All',query=params.get('q')||'';
 useEffect(()=>{let active=true;commerceApi.catalog().then(d=>{if(active)setProducts(Array.isArray(d)?d:d.content||[]);}).catch(e=>{if(active)setError(e.message);}).finally(()=>{if(active)setLoading(false);});return()=>{active=false;};},[]);
 useEffect(()=>{if(location.hash)requestAnimationFrame(()=>document.getElementById(location.hash.slice(1))?.scrollIntoView({behavior:'smooth'}));},[location.hash,location.search]);
 const apiCategories=(()=>{const names=[...new Set(products.map(p=>p.category).filter(Boolean))];const normalized=names.includes('Smartphones')?names.filter(n=>n!=='Mobiles'):names;return normalized.sort((a,b)=>{const ia=CATEGORY_ORDER.indexOf(a),ib=CATEGORY_ORDER.indexOf(b);return (ia<0?99:ia)-(ib<0?99:ib)||a.localeCompare(b);});})();
 const category=rawCategory==='Mobiles'&&apiCategories.includes('Smartphones')?'Smartphones':rawCategory;
 const categoryTiles=apiCategories.map(name=>[name,CATEGORY_ART[name]]).filter(([,art])=>art);
 const filterCategories=['All',...apiCategories];
 const brandChips=[...new Set(products.filter(p=>p.stock>0).map(p=>p.brand).filter(Boolean))].sort();
 const smartphoneCategory=apiCategories.includes('Smartphones')?'Smartphones':apiCategories.includes('Mobiles')?'Mobiles':'Smartphones';
 const accessoryCategories=['Audio','Headphones','Smartwatches','Accessories'];
 const visible=products.filter(p=>(category==='All'||String(p.category||'').toLowerCase()===category.toLowerCase())&&[p.name,p.category,p.spec].some(x=>String(x||'').toLowerCase().includes(query.toLowerCase())));
 const best=products.map(p=>({...p,sales:Number(p.salesCount||0)})).filter(p=>p.sales>0).sort((a,b)=>b.sales-a.sales).slice(0,4);
 const featured=products.filter(p=>p.stock>0).slice(0,4);
 const trending=products.filter(p=>p.stock>0).slice(0,8);
 const budget=products.filter(p=>Number(p.price)<=5000&&p.stock>0).slice(0,4);
 const accessories=products.filter(p=>accessoryCategories.includes(p.category)&&p.stock>0).slice(0,6);
 const filter=c=>{const p=new URLSearchParams(params);c==='All'?p.delete('category'):p.set('category',c);setParams(p,{replace:true});};
 const add=(p,buy)=>{if(cart.addToCart(p)||(buy&&cart.items.some(i=>i.id===p.id))){setNotice(p.name+' Added To Cart');if(buy){if(user?.roles?.includes('BUYER'))nav('/cart');else nav('/login',{state:{from:'/cart'}});}}};
 const scrollCarousel=(ref,dir)=>{const el=ref.current;if(el)el.scrollBy({left:dir*230,behavior:'smooth'});};
 const submitNewsletter=e=>{e.preventDefault();const ok=/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim());if(!ok){setNlError('Enter a valid email address.');return;}setNlError('');setSubscribed(true);};
 return <><Header/><main className="container storefront">
 <HeroCarousel products={products}/>

 <section className="trust-strip">
  {[[ShieldCheck,'Verified Users','Account Verification Before Purchase',''],[BadgeCheck,'Admin Approval','Listings Reviewed for Safety','trust-item-green'],[Check,'Verified Listings','Condition And Price Disclosed',''],[Recycle,'Sustainable Choice','Reuse Gadgets And Reduce E-Waste','trust-item-eco']].map(([Icon,t,d,cls])=>
   <div key={t} className={'trust-item '+(cls||'')}><span className="trust-icon"><Icon size={24}/></span><div><strong>{t}</strong><small>{d}</small></div></div>)}
 </section>

 <div className="promo-grid">
  <section className="promo promo-buy"><div className="promo-copy"><h2>Buy Your Next Gadget</h2><p>Explore New, Used And Refurbished Electronics.</p><Link to="/products" className="primary-button">Explore Gadgets <ArrowRight size={17}/></Link></div><div className="promo-art"><GadgetArt art="buy"/></div></section>
  <section className="promo promo-sell"><div className="promo-copy"><h2><span>Sell</span> Your Gadget</h2><p>Turn Your Old Device Into Cash.</p><Link to="/seller" className="green-button">List Now <ArrowRight size={17}/></Link></div><div className="promo-art"><GadgetArt art="sell"/></div></section>
 </div>

 <section id="services" className="section-block quick-services" aria-labelledby="quick-services-title">
  <div className="section-head"><h2 id="quick-services-title">Quick Services</h2><Link to="/stores" className="discover-link">View All Services <ArrowRight size={15}/></Link></div>
  <div className="quick-service-grid">
   {[[Wrench,'Repair','Book A Repair And Track Progress','/repair','quick-service-card'],[MapPin,'Service','Find Service Centers And Book A Visit','/stores','quick-service-card qs-service'],[Tag,'Sell','List Your Gadget At Your Price','/seller','quick-service-card qs-sell'],[IndianRupee,'Price','Estimate Your Gadget’s Resale Value','/price','quick-service-card qs-price']].map(([Icon,title,detail,to,cls])=>
    <Link key={to} to={to} className={cls}><span className="qs-icon"><Icon size={24} strokeWidth={1.8}/></span><div><h3>{title}</h3><p>{detail}</p></div><ArrowRight className="qs-arrow" size={17}/></Link>)}
  </div>
 </section>

 <section className="section-block">
  <div className="section-head"><h2>Shop By Category</h2><Link to="/categories" className="discover-link">View All Categories →</Link></div>
  <div className="category-grid">
   {categoryTiles.map(([name,art])=><Link key={name} className="category-card" to={'/products?category='+encodeURIComponent(name)}><span className="cat-art-wrap"><GadgetArt art={art}/></span><strong>{name}</strong></Link>)}
  </div>
 </section>

 <section className="section-block">
  <div className="discovery-row">
   <div className="discovery-panel"><h3>Shop By Brand</h3><div className="discovery-chips">{brandChips.map(b=><Link key={b} to={'/products?brand='+encodeURIComponent(b)}>{b}</Link>)}</div></div>
   <div className="discovery-panel"><h3>Shop By Price</h3><div className="discovery-chips">{PRICE_CHIPS.map(n=><Link key={n} to={'/products?max='+n}>Under {money(n)}</Link>)}</div></div>
   <div className="discovery-panel"><h3>Shop By Product Type</h3><div className="discovery-chips">{KIND_CHIPS.map(([k,t])=><Link key={k} to={'/products?kind='+k}>{t}</Link>)}</div></div>
  </div>
 </section>

 <FlashDeals products={products} loading={loading} limit={4}/>

 <section className="section-block featured-row-section">
  <div className="featured-left">
   <div className="section-head"><h2>Featured Gadgets &amp; Best Sellers</h2><Link to="/offers" className="discover-link">View All →</Link></div>
   <p className="discovery-caption">{best.length?'Best Sellers Based On Available Order Data.':'Featured Picks While Sales History Is Being Built.'}</p>
   <div className="featured-compact-grid">
    {(best.length?best:featured).map(p=>
     <article key={p.id} className="featured-compact-card">
      <Link className="fcc-img" to={'/products/'+encodeURIComponent(p.id)} aria-label={'View Details: '+p.name}><GadgetArt art={p.art} imageUrl={p.imageUrl} alt={p.name}/></Link>
      <div className="fcc-body"><ConditionBadge product={p} className="fcc-kind"/><Link className="fcc-name" to={'/products/'+encodeURIComponent(p.id)}>{p.name}</Link><div className="fcc-foot"><ProductPrice product={p} className="fcc-price"/><button type="button" className="fcc-cart" disabled={!p.stock||!cart.ready} aria-label={'Add '+p.name+' To Cart'} onClick={()=>add(p,false)}><ShoppingCart size={15}/></button></div></div>
     </article>)}
   </div>
  </div>
  <div className="featured-right">
   <div className="upgrade-banner">
    <span className="upgrade-label">Upgrade Your Tech for Less</span>
    <p>Discover top gadgets that make sense.</p>
    <Link to="/products" className="primary-button">Shop Now <ArrowRight size={15}/></Link>
    <div className="upgrade-art"><GadgetArt art="laptop"/></div>
   </div>
  </div>
 </section>

 <section className="section-block refurb-video-row">
  <div className="refurb-panel">
   <div className="refurb-art" aria-hidden="true"><GadgetArt art="laptop"/></div>
   <h2>Premium Refurbished Collection</h2>
   <ul className="refurb-checks"><li><Check size={15}/> Quality Checked Devices</li><li><Check size={15}/> Reliable Performance</li><li><Check size={15}/> Better Value</li></ul>
   <Link to="/products?kind=REFURBISHED" className="refurb-cta">Explore Collection <ArrowRight size={15}/></Link>
  </div>
  <div className="video-panel">
   <div className="section-head"><h2><Video size={19} color="#075bbd"/> Video Guides <span className="video-soon-pill">Coming Soon</span></h2></div>
   <p className="video-note">These are static preview images only. Video guides are not available yet.</p>
   <div className="video-grid">
    <div className="video-card video-card-featured" data-theme="dark"><div className="video-thumb-wrap"><span className="video-thumb-art"><GadgetArt art="video"/></span></div><div className="video-meta"><strong>RevoCart – Buy, Sell, Reuse</strong><p>A quick look at buying, selling and reusing gadgets.</p><span className="video-preview-tag">Preview Only</span></div></div>
    <div className="video-side">
     <div className="video-card"><div className="video-thumb-wrap"><span className="video-thumb-art"><GadgetArt art="phone"/></span></div><div className="video-meta"><strong>Refurbished Process</strong><p>How we quality-check devices.</p><span className="video-preview-tag">Preview Only</span></div></div>
     <div className="video-card" data-theme="green"><div className="video-thumb-wrap"><span className="video-thumb-art"><GadgetArt art="laptop"/></span></div><div className="video-meta"><strong>Upgrade &amp; Save</strong><p>Why refurbished makes sense.</p><span className="video-preview-tag">Preview Only</span></div></div>
    </div>
   </div>
  </div>
 </section>

 <section id="listings" className="section-block trending-listings-row">
  <div className="trending-panel">
   <div className="section-head"><h2><Sparkles size={20} color="#f59e0b"/> Trending This Week</h2><Link to="/products" className="discover-link">View All →</Link></div>
   <div className="trending-grid">
    {trending.slice(0,4).map(p=>
     <article key={p.id} className="trending-card">
      <ConditionBadge product={p} className="tc-badge"/>
      <button type="button" className="tc-wish" aria-label={'Save '+p.name+' To Wishlist'} onClick={()=>wish(p)}><Heart size={15} fill={saved.includes(p.id)?'#419c13':'none'}/></button>
      <Link className="tc-img" to={'/products/'+encodeURIComponent(p.id)} aria-label={'View Details: '+p.name}><GadgetArt art={p.art} imageUrl={p.imageUrl} alt={p.name}/></Link>
      <div className="tc-body"><Link className="tc-name" to={'/products/'+encodeURIComponent(p.id)}>{p.name}</Link><p className="tc-spec">{p.spec}</p><ProductPrice product={p}/><button type="button" className="tc-cart-btn outline-button" disabled={!p.stock||!cart.ready} aria-label={'Add '+p.name+' To Cart'} onClick={()=>add(p,false)}><ShoppingCart size={14}/> Add To Cart</button></div>
     </article>)}
   </div>
  </div>
  <div className="verified-panel">
   <div className="section-head"><h2><BadgeCheck size={20} color="#409f11"/> Verified Listings</h2><div className="vl-filters">{filterCategories.map(c=><button key={c} type="button" className={category===c?'active':''} onClick={()=>filter(c)}>{c}</button>)}</div></div>
   {query&&<p>Search Results For “{query}” <button type="button" className="text-link" onClick={()=>setParams({})}>Clear</button></p>}
   {(error||cart.error)&&<p className="alert error">{error||cart.error}</p>}{notice&&<p role="status" className="alert success">{notice} <Link to="/cart">View Cart →</Link></p>}
   {loading?<p className="empty-state">Loading Products...</p>:!visible.length?<p className="empty-state">No Matching Products.</p>:<div className="verified-grid">{visible.slice(0,4).map(p=><ProductCard key={p.id} product={p} saved={saved} cartReady={cart.ready} onWish={wish} onAdd={add}/>)}</div>}
  </div>
 </section>

 <section className="section-block collection-row">
  <div className="coll-banner coll-laptop">
   <div className="coll-copy"><p className="coll-sup">LAPTOP COLLECTION</p><h3>High-performance laptops for work, study and more.</h3><Link to="/products?category=Laptops" className="coll-cta">Shop Laptops <ArrowRight size={15}/></Link></div>
   <div className="coll-art"><GadgetArt art="laptop"/></div>
  </div>
  <div className="coll-banner coll-mobile">
   <div className="coll-copy"><p className="coll-sup">SMARTPHONE COLLECTION</p><h3>Latest smartphones at great value.</h3><Link to={'/products?category='+encodeURIComponent(smartphoneCategory)} className="coll-cta">Shop Smartphones <ArrowRight size={15}/></Link></div>
   <div className="coll-art"><GadgetArt art="phone"/></div>
  </div>
  <div className="coll-banner coll-access">
   <div className="coll-copy"><p className="coll-sup">TRENDING ACCESSORIES</p><h3>Headphones, Earbuds, Smartwatches &amp; more.</h3>
    <div className="carousel-wrap">
     <button type="button" className="carousel-nav prev" aria-label="Previous Accessories" onClick={()=>scrollCarousel(accessoriesRef,-1)}><ChevronLeft size={16}/></button>
     <div className="carousel-scroll" ref={accessoriesRef}>
      {accessories.map(p=><div key={p.id} className="carousel-card">
       <Link className="cc-img-link" to={'/products/'+encodeURIComponent(p.id)} aria-label={'View Details: '+p.name}><GadgetArt art={p.art} imageUrl={p.imageUrl} alt={p.name}/></Link>
       <div className="cc-body"><ConditionBadge product={p} className="cc-kind"/><Link className="cc-name" to={'/products/'+encodeURIComponent(p.id)}>{p.name}</Link><span className="cc-spec">{p.spec}</span><ProductPrice product={p}/></div>
      </div>)}
     </div>
     <button type="button" className="carousel-nav next" aria-label="Next Accessories" onClick={()=>scrollCarousel(accessoriesRef,1)}><ChevronRight size={16}/></button>
    </div>
   </div>
  </div>
 </section>

 <section className="section-block budget-why-row">
  <div className="budget-panel">
   <div className="section-head"><h2><Tag size={20} color="#075bbd"/> Best Deals Under {money(5000)}</h2><Link to="/products?max=5000" className="discover-link">View All →</Link></div>
   <div className="budget-grid">
    {!budget.length&&<p className="empty-state">No Products Under {money(5000)} Right Now.</p>}
    {budget.map(p=>
     <article key={p.id} className="budget-card">
      <Link className="bc-img" to={'/products/'+encodeURIComponent(p.id)} aria-label={'View Details: '+p.name}><GadgetArt art={p.art} imageUrl={p.imageUrl} alt={p.name}/></Link>
      <div className="bc-body"><ConditionBadge product={p} className="bc-kind"/><Link className="bc-name" to={'/products/'+encodeURIComponent(p.id)}>{p.name}</Link><ProductPrice product={p} className="bc-price"/></div>
     </article>)}
   </div>
  </div>
  <div className="why-panel">
   <div className="section-head"><h2>Why Choose RevoCart?</h2></div>
   <div className="why-grid">
    {WHY_ITEMS.map(([Icon,t,d])=><div key={t} className="why-card"><span className="why-icon"><Icon size={20}/></span><strong>{t}</strong><small>{d}</small></div>)}
   </div>
  </div>
 </section>

 <section className="section-block howto-guides-row">
  <div className="howto-panel">
   <div className="section-head"><h2>How RevoCart Works?</h2></div>
   <div className="steps-row">
    {STEPS.map(([n,t,d],i)=><React.Fragment key={n}>{i>0&&<ArrowRight className="step-arrow" size={16}/>}<div className="step-card"><span className="step-num">{n}</span><div><strong>{t}</strong><p>{d}</p></div></div></React.Fragment>)}
   </div>
  </div>
  <div className="guides-panel">
   <div className="section-head"><h2>Shopping Guides</h2><Link to="/products" className="discover-link">View All Guides →</Link></div>
   <div className="guides-list">
    {GUIDES.map(([title,sub,to,Icon])=>
     <Link key={title} className="guide-card" to={to}><span className="guide-img"><Icon size={22}/></span><strong>{title}</strong><small>{sub}</small><ArrowRight className="guide-arrow" size={16}/></Link>)}
   </div>
  </div>
 </section>

 <section className="section-block reviews-newsletter-row">
  <div className="reviews-panel customer-reviews-section">
   <div className="section-head"><h2>Customer Reviews</h2></div>
   <div className="reviews-carousel-wrap">
    <button type="button" className="carousel-nav prev" aria-label="Previous Reviews" onClick={()=>scrollCarousel(reviewsRef,-1)}><ChevronLeft size={16}/></button>
    <div className="reviews-scroll" ref={reviewsRef}>
     {!reviews.length&&<p className="empty-state">No Customer Reviews Yet.</p>}
     {reviews.slice(0,6).map(r=>{const name=r.author||r.customerName||r.buyerName||'Customer';return <article key={r.id||name} className="review-card">
      <div className="review-header"><span className="review-avatar">{name[0]}</span><div className="review-meta"><span className="review-name">{name}</span><span className="review-stars">{Array.from({length:Number(r.rating)||0}).map((_,i)=><Star key={i} size={13} fill="#f5a623" color="#f5a623"/>)}<span className="review-date">{dateText(r.createdAt)}</span></span></div></div>
      <p className="review-text">{r.comment}</p>
      <span className="review-verified"><Check size={13}/> Verified Buyer</span>
     </article>})}
    </div>
    <button type="button" className="carousel-nav next" aria-label="Next Reviews" onClick={()=>scrollCarousel(reviewsRef,1)}><ChevronRight size={16}/></button>
   </div>
  </div>
  <div className="newsletter-section">
   <div className="newsletter-inner">
    <div className="newsletter-copy"><h2>Get the Best Deals &amp; Updates</h2><p>Subscribe to our newsletter and never miss exclusive offers, new arrivals and special campaigns.</p></div>
    <div>
     {subscribed?<p className="nl-success">Thanks for subscribing! We will send the best deals to your inbox.</p>
      :<form className="nl-row" onSubmit={submitNewsletter}><input type="email" aria-label="Email Address" placeholder="Enter your email address" value={email} onChange={e=>setEmail(e.target.value)}/><button type="submit" className="green-button">Subscribe <ArrowRight size={15}/></button></form>}
     {nlError&&<span className="nl-err">{nlError}</span>}
    </div>
   </div>
  </div>
 </section>

 </main><button type="button" className={'back-to-top'+(showTop?' show':'')} aria-label="Back To Top" onClick={()=>window.scrollTo({top:0,behavior:'smooth'})}><ArrowUp size={20}/></button><Footer/></>;
}
