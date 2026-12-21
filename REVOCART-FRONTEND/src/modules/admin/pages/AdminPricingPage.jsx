import React,{useCallback,useEffect,useState} from 'react';
import {commerceApi} from '../../../services/commerceService.js';
import {useAuth} from '../../../hooks/useAuth.js';
import CommerceLayout,{Alert} from '../../../components/common/CommerceLayout.jsx';
import AdminManagementNav from '../components/AdminManagementNav.jsx';
import './AdminDiscountsPage.css';
export default function AdminPricingPage(){
 const {user}=useAuth();
 const [tab,setTab]=useState('tax'),[loading,setLoading]=useState(true),[error,setError]=useState(''),[message,setMessage]=useState(''),[busy,setBusy]=useState(false);
 const [taxes,setTaxes]=useState([]),[gst,setGst]=useState(null),[zones,setZones]=useState([]),[rates,setRates]=useState([]),[rules,setRules]=useState([]);
 const [taxForm,setTaxForm]=useState({categoryId:'',productId:'',hsnSac:'9983',gstRate:18});
 const [zoneForm,setZoneForm]=useState({name:'Default Zone',country:'IN',state:'',city:'',pincodePrefix:'56'});
 const [rateForm,setRateForm]=useState({zoneId:'',rateType:'STANDARD',courierProvider:'Manual',baseRate:50,freeShippingThreshold:0,subsidyType:'NONE',subsidyValue:0,etaMinDays:2,etaMaxDays:5});
 const [ruleForm,setRuleForm]=useState({name:'Promo Rule',applicableProductId:'',applicableCategoryId:'',discountType:'PERCENT',discountValue:10,minQuantity:1,maxDiscountAmount:0,startsAt:'',endsAt:'',priority:1});
 const load=useCallback(async()=>{setLoading(true);setError('');try{
  const [t,g,z,r,pr]=await Promise.all([
   commerceApi.listTaxConfigs(user).catch(()=>[]),
   commerceApi.getGstRegistration(user).catch(()=>null),
   commerceApi.listShippingZones(user).catch(()=>[]),
   commerceApi.listShippingRates(user).catch(()=>[]),
   commerceApi.listPromotionRules(user).catch(()=>[])
  ]);
  setTaxes(Array.isArray(t)?t:[]);setGst(g);setZones(Array.isArray(z)?z:[]);setRates(Array.isArray(r)?r:[]);setRules(Array.isArray(pr)?pr:[]);
 }catch(e){setError(e.message);}finally{setLoading(false);}},[user.id]);
 useEffect(()=>{load();},[load]);
 const run=async(fn,msg)=>{setBusy(true);setError('');setMessage('');try{await fn();setMessage(msg);await load();}catch(e){setError(e.message);}finally{setBusy(false);}};
 return <CommerceLayout pageClass="admin-pricing-page" title="Pricing, GST And Shipping" subtitle="Manage Tax, GST Registration, Shipping Zones/Rates And Promotion Rules."><AdminManagementNav/>
 <Alert error={error} message={message}/>
  <div className="actions" style={{marginBottom:12}}>
  {['tax','gst','shipping','promotions'].map(t=><button key={t} className={tab===t?'primary-button':'outline-button'} onClick={()=>setTab(t)}>{t.toUpperCase()}</button>)}
 </div>
 {loading?<section className="panel">Loading...</section>:
 tab==='tax'?<section className="panel">
  <h2>Tax Configurations</h2>
  <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.saveTaxConfig(user,{categoryId:taxForm.categoryId||null,productId:taxForm.productId||null,hsnSac:taxForm.hsnSac,gstRate:Number(taxForm.gstRate)}),'Tax Saved.')}}>
   <label className="field">Category ID<input value={taxForm.categoryId} onChange={e=>setTaxForm({...taxForm,categoryId:e.target.value})}/></label>
   <label className="field">Product ID<input value={taxForm.productId} onChange={e=>setTaxForm({...taxForm,productId:e.target.value})}/></label>
   <label className="field">HSN/SAC<input value={taxForm.hsnSac} onChange={e=>setTaxForm({...taxForm,hsnSac:e.target.value})}/></label>
   <label className="field">GST Rate %<input type="number" value={taxForm.gstRate} onChange={e=>setTaxForm({...taxForm,gstRate:e.target.value})}/></label>
   <button className="primary-button" disabled={busy} type="submit">Save Tax</button>
  </form>
  <ul>{taxes.map(t=><li key={t.id}>{t.code} {t.name} {t.rate}% <button className="outline-button" onClick={()=>run(()=>commerceApi.setTaxActive(user,t.id,!t.active),'Updated.')}>{t.active?'Deactivate':'Activate'}</button></li>)}</ul>
 </section>:
 tab==='gst'?<section className="panel">
  <h2>GST Registration</h2>
  <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.saveGstRegistration(user,{legalBusinessName:gst?.legalBusinessName||'',businessAddress:gst?.businessAddress||'',gstin:gst?.gstin||'',state:gst?.state||'',stateCode:gst?.stateCode||'',invoiceSeriesPrefix:gst?.invoiceSeriesPrefix||''}),'GST Saved.')}}>
   <label className="field">Legal Business Name<input value={gst?.legalBusinessName||''} onChange={e=>setGst({...gst,legalBusinessName:e.target.value})}/></label>
   <label className="field">Business Address<input value={gst?.businessAddress||''} onChange={e=>setGst({...gst,businessAddress:e.target.value})}/></label>
   <label className="field">GSTIN<input value={gst?.gstin||''} onChange={e=>setGst({...gst,gstin:e.target.value})}/></label>
   <label className="field">State<input value={gst?.state||''} onChange={e=>setGst({...gst,state:e.target.value})}/></label>
   <label className="field">State Code<input value={gst?.stateCode||''} onChange={e=>setGst({...gst,stateCode:e.target.value})}/></label>
   <label className="field">Invoice Series Prefix<input value={gst?.invoiceSeriesPrefix||''} onChange={e=>setGst({...gst,invoiceSeriesPrefix:e.target.value})}/></label>
   <button className="primary-button" disabled={busy} type="submit">Save GST</button>
  </form>
  <pre>{JSON.stringify(gst,null,2)}</pre>
 </section>:
 tab==='shipping'?<section className="panel">
  <h2>Shipping Zones</h2>
  <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.createShippingZone(user,{name:zoneForm.name,country:zoneForm.country,state:zoneForm.state,city:zoneForm.city,pincodePrefix:zoneForm.pincodePrefix}),'Zone Created.')}}>
   <label className="field">Zone Name<input value={zoneForm.name} onChange={e=>setZoneForm({...zoneForm,name:e.target.value})}/></label>
   <label className="field">Country<input value={zoneForm.country} onChange={e=>setZoneForm({...zoneForm,country:e.target.value})}/></label>
   <label className="field">State<input value={zoneForm.state} onChange={e=>setZoneForm({...zoneForm,state:e.target.value})}/></label>
   <label className="field">City<input value={zoneForm.city} onChange={e=>setZoneForm({...zoneForm,city:e.target.value})}/></label>
   <label className="field">Pincode Prefix<input value={zoneForm.pincodePrefix} onChange={e=>setZoneForm({...zoneForm,pincodePrefix:e.target.value})}/></label>
   <button className="primary-button" disabled={busy} type="submit">Create Zone</button>
  </form>
  <ul>{zones.map(z=><li key={z.id}>{z.name} ({(z.pincodePrefixes||[]).join(', ')})</li>)}</ul>
  <h2>Shipping Rates</h2>
  <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.createShippingRate(user,{zoneId:rateForm.zoneId,rateType:rateForm.rateType,courierProvider:rateForm.courierProvider,baseRate:Number(rateForm.baseRate),freeShippingThreshold:Number(rateForm.freeShippingThreshold),subsidyType:rateForm.subsidyType,subsidyValue:Number(rateForm.subsidyValue),etaMinDays:Number(rateForm.etaMinDays),etaMaxDays:Number(rateForm.etaMaxDays)}),'Rate Created.')}}>
   <label className="field">Zone ID<input value={rateForm.zoneId} onChange={e=>setRateForm({...rateForm,zoneId:e.target.value})}/></label>
   <label className="field">Rate Type<input value={rateForm.rateType} onChange={e=>setRateForm({...rateForm,rateType:e.target.value})}/></label>
   <label className="field">Courier<input value={rateForm.courierProvider} onChange={e=>setRateForm({...rateForm,courierProvider:e.target.value})}/></label>
   <label className="field">Base Rate<input type="number" value={rateForm.baseRate} onChange={e=>setRateForm({...rateForm,baseRate:e.target.value})}/></label>
   <label className="field">Free Shipping Threshold<input type="number" value={rateForm.freeShippingThreshold} onChange={e=>setRateForm({...rateForm,freeShippingThreshold:e.target.value})}/></label>
   <label className="field">Subsidy Type<input value={rateForm.subsidyType} onChange={e=>setRateForm({...rateForm,subsidyType:e.target.value})}/></label>
   <label className="field">Subsidy Value<input type="number" value={rateForm.subsidyValue} onChange={e=>setRateForm({...rateForm,subsidyValue:e.target.value})}/></label>
   <label className="field">ETA Min<input type="number" value={rateForm.etaMinDays} onChange={e=>setRateForm({...rateForm,etaMinDays:e.target.value})}/></label>
   <label className="field">ETA Max<input type="number" value={rateForm.etaMaxDays} onChange={e=>setRateForm({...rateForm,etaMaxDays:e.target.value})}/></label>
   <button className="primary-button" disabled={busy} type="submit">Create Rate</button>
  </form>
  <ul>{rates.map(r=><li key={r.id}>{r.zoneId} min {r.minOrderAmount} fee {r.shippingFee} eta {r.etaMinDays}-{r.etaMaxDays}</li>)}</ul>
 </section>:
 <section className="panel">
  <h2>Promotion Rules</h2>
  <form onSubmit={e=>{e.preventDefault();run(()=>commerceApi.createPromotionRule(user,{name:ruleForm.name,applicableProductId:ruleForm.applicableProductId||null,applicableCategoryId:ruleForm.applicableCategoryId||null,discountType:ruleForm.discountType,discountValue:Number(ruleForm.discountValue),minQuantity:Number(ruleForm.minQuantity),maxDiscountAmount:Number(ruleForm.maxDiscountAmount),startsAt:ruleForm.startsAt||null,endsAt:ruleForm.endsAt||null,priority:Number(ruleForm.priority)}),'Rule Created.')}}>
   <label className="field">Name<input value={ruleForm.name} onChange={e=>setRuleForm({...ruleForm,name:e.target.value})}/></label>
   <label className="field">Discount Type<input value={ruleForm.discountType} onChange={e=>setRuleForm({...ruleForm,discountType:e.target.value})}/></label>
   <label className="field">Discount Value<input type="number" value={ruleForm.discountValue} onChange={e=>setRuleForm({...ruleForm,discountValue:e.target.value})}/></label>
   <label className="field">Min Quantity<input type="number" value={ruleForm.minQuantity} onChange={e=>setRuleForm({...ruleForm,minQuantity:e.target.value})}/></label>
   <label className="field">Max Discount<input type="number" value={ruleForm.maxDiscountAmount} onChange={e=>setRuleForm({...ruleForm,maxDiscountAmount:e.target.value})}/></label>
   <label className="field">Applicable Product ID<input value={ruleForm.applicableProductId} onChange={e=>setRuleForm({...ruleForm,applicableProductId:e.target.value})}/></label>
   <label className="field">Applicable Category ID<input value={ruleForm.applicableCategoryId} onChange={e=>setRuleForm({...ruleForm,applicableCategoryId:e.target.value})}/></label>
   <label className="field">Starts At<input value={ruleForm.startsAt} onChange={e=>setRuleForm({...ruleForm,startsAt:e.target.value})}/></label>
   <label className="field">Ends At<input value={ruleForm.endsAt} onChange={e=>setRuleForm({...ruleForm,endsAt:e.target.value})}/></label>
   <label className="field">Priority<input type="number" value={ruleForm.priority} onChange={e=>setRuleForm({...ruleForm,priority:e.target.value})}/></label>
   <button className="primary-button" disabled={busy} type="submit">Create Rule</button>
  </form>
  <ul>{rules.map(r=><li key={r.id}>{r.name} {r.ruleType} <button className="outline-button" onClick={()=>run(()=>commerceApi.setPromotionRuleActive(user,r.id,!r.active),'Updated.')}>{r.active?'Deactivate':'Activate'}</button></li>)}</ul>
 </section>}
 </CommerceLayout>;
}