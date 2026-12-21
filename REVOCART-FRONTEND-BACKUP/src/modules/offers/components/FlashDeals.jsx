import React from 'react';
import {Link} from 'react-router-dom';
import {Zap,ArrowRight,Tag} from 'lucide-react';
import GadgetArt from '../../../components/common/GadgetArt.jsx';
import ProductPrice from '../../product/components/ProductPrice.jsx';
import ConditionBadge from '../../product/components/ConditionBadge.jsx';
import {salePercent} from '../../../constants/promotions.js';
import {money} from '../../../constants/commerceData.js';
import './FlashDeals.css';

export default function FlashDeals({products=[],loading=false,limit}){
 const deals=products.filter(p=>p.stock>0&&salePercent(p)>0).sort((a,b)=>salePercent(b)-salePercent(a));
 const featured=limit?deals.slice(0,limit):deals;
 return <section className="flash-deals" id="flash-deals" aria-labelledby="flash-deals-heading">
  <div className="flash-deals-banner">
   <div className="flash-deals-copy">
    <div className="flash-deals-title"><Zap size={30}/><h2 id="flash-deals-heading">Flash Deals</h2></div>
    <p>{deals.length?'Save On Selected Gadgets With Current Product Discounts.':'Discover Product Discounts As Soon As Admin Publishes Them.'}</p>
    {limit?<Link className="flash-banner-link" to="/offers#flash-deals">View All Deals <ArrowRight size={17}/></Link>:<Link className="flash-banner-link" to="/products">Browse Gadgets <ArrowRight size={17}/></Link>}
   </div>
   <div className="flash-deals-visual" aria-hidden="true">
    <div className="flash-deals-ring ring-one"/><div className="flash-deals-ring ring-two"/>
    <div className="flash-deals-pedestal"/>
    <img className="flash-banner-art" src="/images/revocart-gadget-orbit.webp" alt="" width="1536" height="1024"/>
    <div className="flash-lightning"><Zap size={54} fill="currentColor"/></div>
   </div>
  </div>
  {loading?<p className="flash-empty">Loading Flash Deals...</p>:!featured.length?<p className="flash-empty">No Discounted Products Are Available Right Now.</p>:
   <div className="flash-deals-grid">{featured.map((p,i)=><article className="flash-deal-card" key={p.id} style={{'--flash-delay':Math.min(i,5)*-.65+'s'}}>
    <Link className="flash-card-stage" to={'/products/'+encodeURIComponent(p.id)} aria-label={'View Flash Deal For '+p.name}>
     <div className="flash-card-orbit" aria-hidden="true"/><div className="flash-card-platform" aria-hidden="true"/>
     <div className="flash-card-product"><GadgetArt art={p.art} imageUrl={p.imageUrl} alt={p.name}/></div>
     <span className="flash-discount-ticket"><Tag size={17}/>{salePercent(p)}% Off</span>
    </Link>
    <div className="flash-card-content">
     <ConditionBadge product={p}/>
     <h3>{p.name}</h3>{p.spec&&<p>{p.spec}</p>}
     <ProductPrice product={p}/>
     <span className="flash-card-savings">You Save {money(Number(p.originalPrice)-Number(p.price))}</span>
     <Link className="primary-button" to={'/products/'+encodeURIComponent(p.id)}>View Deal <ArrowRight size={16}/></Link>
    </div>
   </article>)}</div>}
 </section>
}
