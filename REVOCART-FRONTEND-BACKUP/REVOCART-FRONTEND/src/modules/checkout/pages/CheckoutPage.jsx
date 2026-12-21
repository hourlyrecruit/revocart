import React,{useState,useEffect} from 'react';
import {useNavigate,Link} from 'react-router-dom';
import {MapPin,Truck,Store,ArrowRight} from 'lucide-react';
import {useCart} from '../../../hooks/useCart.js';
import {useAuth} from '../../../hooks/useAuth.js';
import CommerceLayout,{Alert,Empty,PriceSummary} from '../../../components/common/CommerceLayout.jsx';
import {commerceApi} from '../../../services/commerceService.js';
import {marketApi} from '../../../services/marketplaceService.js';
import {money} from '../../../constants/commerceData.js';
import './CheckoutPage.css';
const blank={name:'',phone:'',line:'',city:'',state:'',pin:''};
const pickupBlank={name:'',phone:''};
export default function CheckoutPage(){
 const c=useCart(),{user}=useAuth(),nav=useNavigate();
 const [saved,setSaved]=useState([]),[address,setAddress]=useState({...blank,name:user.name||''}),[delivery,setDelivery]=useState('standard'),[save,setSave]=useState(false),[error,setError]=useState(''),[busy,setBusy]=useState(false);
 const [coupon,setCoupon]=useState(''),[options,setOptions]=useState([]),[preview,setPreview]=useState(null);
 const [fulfillment,setFulfillment]=useState('DELIVERY'),[stores,setStores]=useState([]),[storeId,setStoreId]=useState(''),[pickupContact,setPickupContact]=useState({...pickupBlank,name:user.name||''});
 useEffect(()=>{let active=true;Promise.all([commerceApi.addresses(user),commerceApi.deliveryOptions(),marketApi.stores().catch(()=>[])]).then(([a,d,s])=>{if(active){const list=Array.isArray(d)?d:d.content||[];setSaved(Array.isArray(a)?a:a.content||[]);setOptions(list);setDelivery(list[0]?.id||'');setStores(Array.isArray(s)?s:s.content||[]);}}).catch(e=>{if(active)setError(e.message);});return()=>{active=false;};},[user.id]);
 const option=options.find(x=>x.id===delivery);
 const runQuote=async(cp=coupon)=>{await c.sync();const q=await commerceApi.quote(user,c.items,delivery,address,cp,fulfillment,storeId||null,pickupContact);setPreview(q);return q;};
 const submit=async e=>{e.preventDefault();setBusy(true);setError('');try{const q=await runQuote();if(save&&fulfillment==='DELIVERY'){await commerceApi.saveAddress(user,address);setSaved(await commerceApi.addresses(user));}nav('/payment',{state:{quote:q,requestId:crypto.randomUUID()}});}catch(e){setError(e.message);}finally{setBusy(false);}};
 return <CommerceLayout pageClass="checkout-page" title="Secure Checkout" subtitle="Choose Your Address And Delivery Preference" step={2}><Alert error={error||c.error}/>{!c.ready?<p>Loading Cart...</p>:!c.items.length?<Empty title="Your Cart Is Empty" detail="Add A Gadget Before Checking Out."/>:<form className="checkout-grid" onSubmit={submit}><div className="stack"><section className="panel"><h2><MapPin size={21}/> Fulfillment</h2><div className="actions" style={{marginBottom:12}}><button type="button" className={fulfillment==='DELIVERY'?'primary-button':'outline-button'} onClick={()=>setFulfillment('DELIVERY')}>Delivery</button><button type="button" className={fulfillment==='PICKUP'?'primary-button':'outline-button'} onClick={()=>setFulfillment('PICKUP')}>Store Pickup</button></div>
 {fulfillment==='DELIVERY'?<>
 {saved.length>0&&<label className="field">Select Saved Address<select defaultValue="" onChange={e=>{if(e.target.value!=='')setAddress(saved[Number(e.target.value)]);}}><option value="">Choose Address</option>{saved.map((a,i)=><option key={i} value={i}>{a.line}, {a.city}</option>)}</select></label>}
 <div className="form-grid">{[['name','Full Name','text'],['phone','Mobile Number','tel'],['line','House / Street Address','text'],['city','City','text'],['state','State','text'],['pin','PIN Code','text']].map(([k,label,type])=><label key={k} className={'field '+(k==='line'?'wide':'')}>{label}<input required type={type} value={address[k]} pattern={k==='pin'?'[0-9]{6}':k==='phone'?'[0-9]{10}':undefined} maxLength={k==='pin'?6:k==='phone'?10:150} onChange={e=>setAddress({...address,[k]:e.target.value})}/></label>)}</div>
 {<label className="check-field"><input type="checkbox" checked={save} onChange={e=>setSave(e.target.checked)}/> Save Address For Future Orders</label>}
 </>:<>
 <label className="field">Pickup Store<select required value={storeId} onChange={e=>setStoreId(e.target.value)}><option value="">Choose Store</option>{stores.map(s=><option key={s.id} value={s.id}>{s.name} – {s.city}</option>)}</select></label>
 <div className="form-grid">{[['name','Pickup Contact Name','text'],['phone','Pickup Contact Phone','tel']].map(([k,label,type])=><label key={k} className="field">{label}<input required type={type} value={pickupContact[k]} pattern={k==='phone'?'[0-9]{10}':undefined} maxLength={k==='phone'?10:150} onChange={e=>setPickupContact({...pickupContact,[k]:e.target.value})}/></label>)}</div>
 </>}
 </section>
 {fulfillment==='DELIVERY'&&<section className="panel"><h2><Truck size={21}/> Delivery Options</h2>{options.map(d=><label className={'option-card '+(delivery===d.id?'selected':'')} key={d.id}><input type="radio" name="delivery" value={d.id} checked={delivery===d.id} onChange={()=>setDelivery(d.id)}/><span><strong>{d.label}</strong><small>Estimated {d.days} Business Days</small></span><strong>{money(d.fee)}</strong></label>)}<small>Final Options, Fees And Timing Are Subject To Server Validation.</small></section>}
 </div>
 <PriceSummary subtotal={preview?.subtotal??c.total} shipping={preview?.shipping??option?.fee} tax={preview?.tax} discount={preview?.discount} total={preview?.total??(c.total+(option?.fee||0))} title="Order Summary">{c.items.map(i=><p key={i.id}>{i.name} × {i.qty}</p>)}
 <div className="actions" style={{marginBottom:12}}>
  <label className="field">Coupon Code (Optional)<input value={coupon} onChange={e=>setCoupon(e.target.value.toUpperCase())} placeholder="Enter Coupon Code"/></label>
  <button type="button" className="outline-button" disabled={busy} onClick={async()=>{setBusy(true);setError('');try{await runQuote();}catch(e){setError(e.message);}finally{setBusy(false);}}}>Apply Coupon</button>
 </div>
 <Link className="text-link" to="/offers">View Available Offers</Link>
 <button className="primary-button full" disabled={busy||!option&&fulfillment==='DELIVERY'}>{busy?'Validating...':'Continue To Payment'} <ArrowRight size={17}/></button>
 </PriceSummary></form>}</CommerceLayout>;
}