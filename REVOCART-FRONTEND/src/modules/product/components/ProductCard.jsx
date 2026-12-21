import React from 'react';
import {Link} from 'react-router-dom';
import {Check,Heart,ShoppingCart,ShoppingBag} from 'lucide-react';
import GadgetArt from '../../../components/common/GadgetArt.jsx';
import ProductPrice from './ProductPrice.jsx';
import ConditionBadge from './ConditionBadge.jsx';

export default function ProductCard({product:p,variant='default',saved=[],cartReady=false,onWish,onAdd}){
 const isSaved=Array.isArray(saved)?saved.includes(p.id):false;
 const detailPath='/products/'+encodeURIComponent(p.id);
 return <article className={'verified-card product-card-'+variant}>
  <div className="vc-top">
   <span className="vc-verified"><Check size={12}/> {p.stock>0?'Verified':'Sold Out'}</span>
   <ConditionBadge product={p}/>
  </div>
  <button type="button" className="vc-wish" aria-label={'Save '+p.name+' To Wishlist'} onClick={()=>onWish&&onWish(p)}><Heart size={15} fill={isSaved?'#419c13':'none'}/></button>
  <Link className="vc-img" to={detailPath} aria-label={'View Details: '+p.name}><GadgetArt art={p.art} imageUrl={p.imageUrl} alt={p.name}/></Link>
  <div className="vc-body">
   <Link className="vc-name" to={detailPath}>{p.name}</Link>
   {p.spec&&<p className="vc-spec">{p.spec}</p>}
   <ProductPrice product={p}/>
  </div>
  <div className="pc-actions">
   <button type="button" disabled={!p.stock||!cartReady} className="outline-button" aria-label="Add To Cart" onClick={()=>onAdd&&onAdd(p,false)}><ShoppingCart size={14}/> Add To Cart</button>
   <button type="button" disabled={!p.stock||!cartReady} className="primary-button" aria-label="Buy Now" onClick={()=>onAdd&&onAdd(p,true)}><ShoppingBag size={14}/> Buy Now</button>
  </div>
 </article>;
}
