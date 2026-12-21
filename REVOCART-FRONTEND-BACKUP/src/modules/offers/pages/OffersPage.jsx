import React,{useEffect,useState} from 'react';
import {Link,useLocation} from 'react-router-dom';
import {Gift,Tag,Recycle,ArrowRight} from 'lucide-react';
import CommerceLayout,{Alert} from '../../../components/common/CommerceLayout.jsx';
import FlashDeals from '../components/FlashDeals.jsx';
import {commerceApi} from '../../../services/commerceService.js';
import {marketApi} from '../../../services/marketplaceService.js';
import {couponLabel} from '../../../constants/promotions.js';
import {money} from '../../../constants/commerceData.js';
import './OffersPage.css';

const orbitImage='/images/revocart-gadget-orbit.webp';

export default function OffersPage(){
 const [offers,setOffers]=useState([]),[error,setError]=useState(''),[products,setProducts]=useState([]),[loading,setLoading]=useState(true);
 const {hash}=useLocation();
 useEffect(()=>{let active=true;const refresh=()=>{marketApi.offers().then(r=>{if(active)setOffers(Array.isArray(r)?r:r.content||[]);}).catch(e=>{if(active)setError(e.message);});commerceApi.catalog().then(r=>{if(active)setProducts(Array.isArray(r)?r:r.content||[]);}).catch(e=>{if(active)setError(e.message);}).finally(()=>{if(active)setLoading(false);});};refresh();window.addEventListener('storage',refresh);return()=>{active=false;window.removeEventListener('storage',refresh);};},[]);
 useEffect(()=>{if(hash==='#flash-deals'&&!loading)requestAnimationFrame(()=>document.getElementById('flash-deals')?.scrollIntoView({behavior:'smooth'}));},[hash,loading]);
 return <CommerceLayout title="Offers & Cashback" pageClass="offers-page" subtitle="Explore Campaigns, Flash Sales And Refurbished Deals.">
 <Alert error={error}/>
 <section className="offers-feature">
   <div className="offers-feature-copy">
    <h2>More Tech. <span>More Savings.</span></h2>
    <p>Find Current Campaigns And Discounts On Eligible Gadgets.</p>
    <Link className="primary-button" to="/products">Explore Gadgets <ArrowRight size={17}/></Link>
   </div>
   <div className="offers-feature-art" aria-hidden="true"><div className="offers-feature-orbit"/><img src={orbitImage} alt="" width="1536" height="1024"/><Tag size={44}/></div>
 </section>
 <FlashDeals products={products} loading={loading}/>
 {!loading && !offers.length && <section className="panel"><p>No campaigns are available right now.</p></section>}
 <div className="offer-grid">{offers.map(o=>{
   const coupon=o.type==='COUPON',exchange=o.type==='EXCHANGE',Icon=coupon?Tag:exchange?Recycle:Gift;
   return <article className={'panel offer-card '+(coupon?'offer-voucher':exchange?'offer-exchange':'offer-promotion')} key={o.id}>
    <div className="offer-poster">
     <div className="offer-poster-orbit" aria-hidden="true"/>
     <img className="offer-poster-art" src={orbitImage} alt="" width="1536" height="1024" loading="lazy"/>
     <div className="offer-poster-copy"><Icon className="offer-poster-icon" size={26}/><h2>{o.title}</h2>{coupon&&<strong>{couponLabel(o)}</strong>}</div>
    </div>
    <div className="offer-body">
     <p>{o.description}</p>
     {coupon&&<><div className="offer-code"><Tag size={16}/><span>{couponLabel(o)} · <strong>{o.code}</strong></span></div>
     <small>Minimum Order {money(o.min||0)}{o.cap>0?' · Maximum Discount '+money(o.cap):''}</small>{o.endsAt&&<small>Valid Through {o.endsAt}</small>}</>}
     <Link className="primary-button" to="/products">Explore Gadgets <ArrowRight size={16}/></Link>
    </div>
   </article>;
 })}</div>
 </CommerceLayout>;
}
