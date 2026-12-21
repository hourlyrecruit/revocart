import React,{useEffect,useState} from 'react';
import {Link} from 'react-router-dom';
import {ArrowRight,Leaf,Recycle,Globe,Gift,Tag,Pause,Play} from 'lucide-react';
import GadgetArt from '../../../components/common/GadgetArt.jsx';
import {marketApi} from '../../../services/marketplaceService.js';
import {couponLabel,salePercent} from '../../../constants/promotions.js';
import {money} from '../../../constants/commerceData.js';
import './HeroCarousel.css';

const orbitImage='/images/revocart-gadget-orbit.webp';
const earthImage='/images/revocart-phone-earth.webp';

/* The artwork is decorative; offer text, links and prices remain real UI. */
function HeroStage({slide}){
 const sale=slide.theme==='sale',coupon=slide.theme==='coupon',eco=slide.theme==='eco';
 const TicketIcon=eco||slide.theme==='refurb'||slide.type==='EXCHANGE'?Recycle:coupon?Gift:Tag;
 return <div className={'hero-stage'+(sale?' hero-stage-product':'')} aria-hidden="true">
   <span className="hero-stage-glow"/>
   <div className="hero-orbit-plane hero-orbit-outer"><i/><i/></div>
   <div className="hero-orbit-plane hero-orbit-inner"><i/></div>
   <div className="hero-stage-platform"/>
   <div className={'hero-stage-art'+(sale?' hero-stage-art-product':'')}>
    {sale?<GadgetArt art={slide.product.art} imageUrl={slide.product.imageUrl}/>:<img src={eco?earthImage:orbitImage} alt="" width="1536" height="1024" draggable="false"/>}
   </div>
   {!eco&&<div className="hero-stage-ticket">
     <TicketIcon size={30} strokeWidth={1.8}/>
     {coupon?<><strong>{couponLabel(slide)}</strong><span>Checkout Discount</span></>:sale?<><strong>{salePercent(slide.product)}% Off</strong><span>Admin Price Drop</span></>:<strong>{eco||slide.theme==='refurb'||slide.type==='EXCHANGE'?'Reuse':'Explore Offers'}</strong>}
   </div>}
   <span className="hero-stage-spark spark-a">✦</span><span className="hero-stage-spark spark-b">✧</span><span className="hero-stage-spark spark-c">✦</span>
 </div>;
}

export default function HeroCarousel({products=[]}){
 const [offers,setOffers]=useState([]),[index,setIndex]=useState(0),[paused,setPaused]=useState(false),[hover,setHover]=useState(false),[focused,setFocused]=useState(false);
 useEffect(()=>{const load=()=>marketApi.offers().then(r=>setOffers(Array.isArray(r)?r:r.content||[])).catch(()=>{});load();window.addEventListener('storage',load);return()=>window.removeEventListener('storage',load);},[]);
 const deals=products.filter(p=>p.stock>0&&salePercent(p)>0).sort((a,b)=>salePercent(b)-salePercent(a));
 const slides=[{id:'eco',theme:'eco'},{id:'refurb',theme:'refurb',title:'Premium Refurbished Gadgets'},{id:'sell',theme:'sell'},...offers.filter(o=>o.featured!==false).map(o=>({id:o.id,theme:o.type==='COUPON'?'coupon':'campaign',...o})),...(deals.length?[{id:'sales',theme:'sale',product:deals[0]}]:[])];
 const count=slides.length,slide=slides[index%count];
 useEffect(()=>{if(paused||hover||focused||window.matchMedia?.('(prefers-reduced-motion: reduce)')?.matches)return;const t=setInterval(()=>setIndex(i=>(i+1)%count),6500);return()=>clearInterval(t);},[count,paused,hover,focused]);
 const advance=n=>setIndex(i=>(i+n+count)%count);
 return <section className={'hero-banner hero-market hero-'+slide.theme+(paused?' hero-motion-paused':'')} aria-label="RevoCart Offers And Gadgets" onMouseEnter={()=>setHover(true)} onMouseLeave={()=>setHover(false)} onFocusCapture={()=>setFocused(true)} onBlurCapture={e=>{if(!e.currentTarget.contains(e.relatedTarget))setFocused(false);}}>
   <div className="hero-light-field" aria-hidden="true"/>
   <div className={'hero-copy'+(slide.theme==='eco'?'':' hero-special-copy')} key={slide.id}>
    {slide.theme==='eco'?<>
      <div className="hero-wordmark">REVO<span>CART</span></div><h1>Upgrade Your Tech. Spend Smarter.</h1>
      <h2>Premium New, Used And Refurbished Electronics</h2><p>Discover quality gadgets at great value and give your tech a second life.</p>
      <div className="hero-values">{[[Leaf,'Reduce E-Waste'],[Recycle,'Reuse Devices'],[Globe,'Greener Planet']].map(([Icon,t])=><div key={t}><Icon size={23}/><span>{t}</span></div>)}</div>
      <div className="hero-cta-row"><a className="hero-cta" href="#listings">Explore Gadgets <ArrowRight size={17}/></a><Link className="hero-cta hero-cta-secondary" to="/seller">Sell Your Device <ArrowRight size={17}/></Link></div>
    </>:slide.theme==='coupon'?<>
      <span className="hero-campaign-label"><Gift size={18}/> {slide.title}</span>
      <h1>{couponLabel(slide)}</h1><h2>More Tech. More Savings.</h2><p>{slide.description}</p>
      <div className="hero-code"><span>Use Code</span><strong>{slide.code}</strong></div>
      <small>Minimum Order {money(slide.min||0)}{slide.cap>0?' · Maximum Discount '+money(slide.cap):''}{slide.endsAt?' · Valid Through '+slide.endsAt:''}</small>
      <Link className="hero-cta" to="/offers">View Offer <ArrowRight size={17}/></Link>
    </>:slide.theme==='sale'?<>
      <span className="hero-campaign-label"><Tag size={18}/> Flash Deals · Gadget Price Drops</span>
      <h1>Save {salePercent(slide.product)}% On</h1><h2>{slide.product.name}</h2>
      <p>{slide.product.spec} · {slide.product.condition} Condition</p>
      <div className="hero-code"><strong>{money(slide.product.price)}</strong><del>{money(slide.product.originalPrice)}</del></div>
      <Link className="hero-cta" to={'/products/'+encodeURIComponent(slide.product.id)}>View This Deal <ArrowRight size={17}/></Link>
    </>:slide.theme==='sell'?<>
      <span className="hero-campaign-label"><Recycle size={18}/> Sell Your Old Device</span>
      <h1>Sell Your Old Device</h1>
      <h2>Turn Your Old Device Into Cash</h2>
      <p>List your gadget at your price and reach verified buyers.</p>
      <Link className="hero-cta" to="/seller">Sell Now <ArrowRight size={17}/></Link>
    </>:<>
      <span className="hero-campaign-label"><Recycle size={18}/> {slide.title||'Smart Upgrades'}</span>
      <h1>{slide.theme==='refurb'?(slide.title||'Better Tech. Less Waste.'):slide.title}</h1>
      <p>{slide.description||'Explore Refurbished Gadgets And Give Quality Electronics A Second Life.'}</p>
      <Link className="hero-cta" to={slide.theme==='refurb'?'/products?kind=REFURBISHED':'/offers'}>{slide.theme==='refurb'?'Shop Refurbished':'Explore Campaign'} <ArrowRight size={17}/></Link>
    </>}
   </div>
   <HeroStage key={'stage-'+slide.id} slide={slide}/>
   <div className="slide-dots">{slides.map((s,i)=><button key={s.id} aria-label={'Banner '+(i+1)} aria-pressed={i===index%count} onClick={()=>setIndex(i)} className={i===index%count?'active':''}/>)}</div>
   <button className="hero-pause" aria-label={paused?'Play Automatic Banners':'Pause Automatic Banners'} aria-pressed={paused} onClick={()=>setPaused(p=>!p)}>{paused?<Play size={17}/>:<Pause size={17}/>}</button>
 </section>
}
