import React,{useEffect,useState} from 'react';
import {Link,useNavigate,useSearchParams} from 'react-router-dom';
import {Heart,ShoppingCart,Scale,Search,SlidersHorizontal,ChevronRight} from 'lucide-react';
import CommerceLayout,{Alert,Empty} from '../../../components/common/CommerceLayout.jsx';
import GadgetArt from '../../../components/common/GadgetArt.jsx';
import {commerceApi} from '../../../services/commerceService.js';
import {marketApi,CATEGORIES,loadCategories} from '../../../services/marketplaceService.js';
import {useAuth} from '../../../hooks/useAuth.js';
import {useCart} from '../../../hooks/useCart.js';
import {money,labelStatus} from '../../../constants/commerceData.js';
import ProductPrice from '../components/ProductPrice.jsx';
import './CatalogPage.css';
export default function CatalogPage(){
 const {user}=useAuth(),cart=useCart(),navigate=useNavigate(),[params]=useSearchParams();
 const PAGE_SIZE=24;
 const [products,setProducts]=useState([]),[categories,setCategories]=useState(CATEGORIES),[page,setPage]=useState(0),[filters,setFilters]=useState({q:params.get('q')||'',brand:params.get('brand')||'',category:params.get('category')||'',kind:params.get('kind')||'',condition:'',max:params.get('max')||'',spec:'',sort:'featured'}),[saved,setSaved]=useState([]),[comp,setComp]=useState([]),[inquiries,setInquiries]=useState([]),[err,setErr]=useState(''),[message,setMessage]=useState(''),[offers,setOffers]=useState({}),[showFilters,setShowFilters]=useState(false);
 const changed=(k,v)=>{setFilters(f=>({...f,[k]:v}));setPage(0);};
 const clearFilters=()=>setFilters({q:'',brand:'',category:'',kind:'',condition:'',max:'',spec:'',sort:'featured'});
 const activeFilterCount=[filters.q,filters.brand,filters.category,filters.kind,filters.condition,filters.max,filters.spec].filter(Boolean).length;
 useEffect(()=>{loadCategories().then(setCategories);marketApi.wishlist(user).then(r=>setSaved(Array.isArray(r)?r:[])).catch(e=>setErr(e.message));if(user?.roles?.includes('BUYER'))marketApi.inquiries(user).then(r=>setInquiries(Array.isArray(r)?r:r.content||[])).catch(()=>{});},[user?.id]);
 useEffect(()=>{const t=setTimeout(()=>{commerceApi.catalog({query:filters.q,category:filters.category,brand:filters.brand,productType:filters.kind,sort:filters.sort,page,size:PAGE_SIZE}).then(r=>setProducts(Array.isArray(r)?r:r.content||[])).catch(e=>setErr(e.message));},300);return()=>clearTimeout(t);},[filters.q,filters.category,filters.brand,filters.kind,filters.sort,page]);
 useEffect(()=>{setFilters(f=>({...f,q:params.get('q')||'',brand:params.get('brand')||'',category:params.get('category')||'',kind:params.get('kind')||'',max:params.get('max')||''}));},[params.toString()]);
 const brands=[...new Set([filters.brand,...products.map(p=>p.brand)].filter(Boolean))];
 const categoryOptions=[...new Set([filters.category,...categories].filter(Boolean))];
 const actual=p=>{const a=inquiries.find(x=>x.buyerId===user?.id&&x.listingId===p.id&&x.status==='ACCEPTED');return a?{...p,price:Number(a.amount)}:p;};
 const visible=products.map(actual).filter(p=>(!filters.q||[p.name,p.brand,p.spec,p.category,p.sku].join(' ').toLowerCase().includes(filters.q.toLowerCase()))&&(!filters.brand||String(p.brand||'').toLowerCase()===filters.brand.toLowerCase())&&(!filters.category||String(p.category||'').toLowerCase()===filters.category.toLowerCase())&&(!filters.kind||String(p.kind||'').toUpperCase()===filters.kind.toUpperCase())&&(!filters.condition||String(p.condition||'').toLowerCase()===filters.condition.toLowerCase())&&(!filters.max||p.price<=Number(filters.max))&&(!filters.spec||p.spec?.toLowerCase().includes(filters.spec.toLowerCase())));
 if(filters.sort==='low')visible.sort((a,b)=>a.price-b.price);if(filters.sort==='high')visible.sort((a,b)=>b.price-a.price);
 const add=(p,buy)=>{if(cart.addToCart(p)||(buy&&cart.items.some(i=>i.id===p.id))){setMessage(p.name+' Added To Cart.');if(buy){if(user?.roles?.includes('BUYER'))navigate('/cart');else navigate('/login',{state:{from:'/cart'}});}}};
 const wish=async p=>{if(!user){navigate('/login',{state:{from:'/products'}});return;}try{const r=await marketApi.toggleWishlist(user,p.id);setSaved(Array.isArray(r)?r:[]);}catch(e){setErr(e.message);}};
 const offer=async p=>{if(!user){navigate('/login',{state:{from:'/products'}});return;}try{await marketApi.offer(user,p,Number(offers[p.id]));setMessage('Offer Sent To Seller. Check Your Profile For Responses.');}catch(e){setErr(e.message);}};
 return <CommerceLayout pageClass="catalog-page" title="Buy Electronic Gadgets" subtitle="Browse New, Used And Quality-Checked Refurbished Devices.">
  <Alert error={err||cart.error} message={message}/>
  <nav className="catalog-breadcrumb" aria-label="Breadcrumb"><Link to="/">Home</Link><ChevronRight size={14}/><span>Buy Electronic Gadgets</span></nav>
  <div className="catalog-toolbar">
   <button type="button" className="filter-toggle" onClick={()=>setShowFilters(s=>!s)}><SlidersHorizontal size={16}/> Filters{activeFilterCount>0&&<span className="filter-count">{activeFilterCount}</span>}</button>
   <span className="catalog-count">{visible.length} Gadgets</span>
   <Link className="text-link" to="/wishlist">View Wishlist →</Link>
  </div>
  <div className={`catalog-filters ${showFilters?'open':''}`}>
   <label className="field">Search<input value={filters.q} onChange={e=>changed('q',e.target.value)} placeholder="Search Gadgets"/></label>
   {[['brand','Brand',brands],['category','Category',categoryOptions],['kind','Product Type',['NEW','USED','REFURBISHED']],['condition','Condition',['New','Excellent','Very Good','Good','Fair']],['sort','Sort By',['featured','low','high']]].map(([k,l,opts])=><label key={k} className="field">{l}<select value={filters[k]} onChange={e=>changed(k,e.target.value)}>{k!=='sort'&&<option value="">All</option>}{opts.map(o=><option key={o} value={o}>{o==='low'?'Price: Low To High':o==='high'?'Price: High To Low':k==='brand'?o:labelStatus(o)}</option>)}</select></label>)}
   <label className="field">Maximum Price (₹)<input type="number" min="0" value={filters.max} onChange={e=>changed('max',e.target.value)}/></label>
   <label className="field">Specification<input value={filters.spec} onChange={e=>changed('spec',e.target.value)} placeholder="Example: 128 GB"/></label>
   <button className="outline-button clear-filters" onClick={clearFilters}>Clear Filters</button>
  </div>
  {comp.length>0&&<section className="panel compare-panel"><h2>Compare Products ({comp.length}/3)</h2><div className="catalog-compare">{products.filter(p=>comp.includes(p.id)).map(p=><div key={p.id}><GadgetArt art={p.art} imageUrl={p.imageUrl}/><h3>{p.name}</h3><p>{p.brand||'Unspecified Brand'} · {labelStatus(p.kind)}</p><p>{p.spec}</p><p>{p.condition} · {p.warranty}</p><strong>{money(actual(p).price)}</strong><button className="text-link" onClick={()=>setComp(c=>c.filter(x=>x!==p.id))}>Remove</button></div>)}</div></section>}
  {!visible.length?<Empty title="No Matching Gadgets" detail="Change The Filters To Explore More Products." to="/products" cta="View Catalog"/>:<div className="catalog-grid">{visible.map(p=><article className="catalog-product" key={p.id}><div className="catalog-image"><Link to={'/products/'+encodeURIComponent(p.id)} aria-label={'View Details: '+p.name}><GadgetArt art={p.art} imageUrl={p.imageUrl} alt={p.name}/></Link><button className="wish-icon" aria-label={'Wishlist '+p.name} onClick={()=>wish(p)}><Heart size={18} fill={saved.includes(p.id)?'#419c13':'none'}/></button></div><div className="catalog-body"><span className="status-chip">{labelStatus(p.kind)}</span><Link className="catalog-title" to={'/products/'+encodeURIComponent(p.id)}><h3>{p.name}</h3></Link><p className="catalog-spec">{p.spec} · {p.condition}</p><ProductPrice product={p}/><div className="catalog-meta-row"><small>{p.stock} Available</small><small>{p.seller}</small></div><small className="catalog-warranty">Warranty: {p.warranty}</small><div className="catalog-actions"><button className="outline-button" disabled={!p.stock||!cart.ready} onClick={()=>add(p,false)}><ShoppingCart size={16}/> Add To Cart</button><button className="primary-button" disabled={!p.stock||!cart.ready} onClick={()=>add(p,true)}>Buy Now</button></div><label className="compare-check"><input type="checkbox" checked={comp.includes(p.id)} disabled={!comp.includes(p.id)&&comp.length===3} onChange={()=>setComp(c=>c.includes(p.id)?c.filter(x=>x!==p.id):[...c,p.id])}/> Compare</label>{p.negotiable&&<><label className="field offer-field">Your Offer (₹)<input type="number" min="1" max={p.price} value={offers[p.id]||''} onChange={e=>setOffers({...offers,[p.id]:e.target.value})}/></label><button className="green-button" onClick={()=>offer(p)}>Send Offer</button></>}</div></article>)}</div>}
  <div className="catalog-pagination"><button className="outline-button" disabled={page===0} onClick={()=>setPage(p=>Math.max(0,p-1))}>Previous</button><span>Page {page+1}</span><button className="outline-button" disabled={products.length<PAGE_SIZE} onClick={()=>setPage(p=>p+1)}>Next</button></div>
 </CommerceLayout>;
}