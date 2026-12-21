import React,{useEffect,useState} from 'react';
import {Link,useNavigate} from 'react-router-dom';
import CommerceLayout,{Alert,Empty} from '../../../components/common/CommerceLayout.jsx';
import GadgetArt from '../../../components/common/GadgetArt.jsx';
import {commerceApi} from '../../../services/commerceService.js';
import {marketApi} from '../../../services/marketplaceService.js';
import {useAuth} from '../../../hooks/useAuth.js';
import {useCart} from '../../../hooks/useCart.js';
import ProductPrice from '../../product/components/ProductPrice.jsx';
import './WishlistPage.css';
export default function WishlistPage(){const {user}=useAuth(),cart=useCart(),nav=useNavigate(),[ids,setIds]=useState([]),[products,setProducts]=useState([]),[error,setError]=useState('');const refresh=async()=>{try{const ids=await marketApi.wishlist(user);const items=await Promise.all((ids||[]).map(id=>commerceApi.product(id).catch(()=>null)));setIds(Array.isArray(ids)?ids:[]);setProducts(items.filter(Boolean));}catch(e){setError(e.message);}};useEffect(()=>{refresh();},[user?.id]);const remove=async id=>{try{await marketApi.toggleWishlist(user,id);refresh();}catch(e){setError(e.message);}};const saved=products.filter(p=>ids.includes(p.id));return <CommerceLayout pageClass="wishlist-page" title="My Wishlist" subtitle="Save Your Favourite Gadgets For Later."><Alert error={error||cart.error}/>{saved.length?<div className="wishlist-grid">{saved.map(p=><article className="panel wishlist-item" key={p.id}><Link to={'/products/'+encodeURIComponent(p.id)} aria-label={'View Details: '+p.name}><GadgetArt art={p.art} imageUrl={p.imageUrl}/><h2>{p.name}</h2></Link><ProductPrice product={p}/><div className="actions"><button disabled={!p.stock} className="primary-button" onClick={()=>{if(cart.addToCart(p))nav('/cart');}}>Add To Cart</button><button className="outline-button" onClick={()=>remove(p.id)}>Remove</button></div></article>)}</div>:<Empty title="Your Wishlist Is Empty" detail="Save Devices From The Buy Page." to="/products" cta="Browse Gadgets"/>}</CommerceLayout>}
