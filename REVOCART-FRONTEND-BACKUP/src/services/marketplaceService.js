import {apiRequest} from './apiClient.js';
import {commerceApi,mapUser,mapProduct,attachAvailability} from './commerceService.js';
const normalizeSlot=(s)=>String(s??'').replace(/\u2013/g,'-');
const call=(path,method='GET',body)=>apiRequest(path,{method,...(body===undefined?{}:{body:JSON.stringify(body)})});
const mapStore=s=>({id:s.id,code:s.code,name:s.name,city:s.city,area:s.city,address:[s.addressLine1,s.addressLine2].filter(Boolean).join(', '),hours:s.openTime&&s.closeTime?s.openTime+' - '+s.closeTime:'',services:'Buy, Sell, Repair',stock:'',active:s.active,raw:s});
const toE164=phone=>{const raw=String(phone||'').trim();if(!raw)return null;const digits=raw.replace(/\D/g,'');if(digits.length===12&&digits.startsWith('91'))return '+91'+digits.slice(2);if(!/^\d{10}$/.test(digits))throw Error('Enter A Valid 10-Digit Mobile Number.');return '+91'+digits;};
const localPhone=phone=>{const value=String(phone||'');if(/^\+91\d{10}$/.test(value))return value.slice(3);return /^\d{10}$/.test(value)?value:'';};
const mapProfile=p=>{const u=mapUser(p);return {...u,phone:localPhone(u.phone)};};
const staff=u=>{if(!u?.roles?.some(r=>['ADMIN','SUPER_ADMIN'].includes(r)))throw Error('Administrator Access Required.');};
const signed=u=>{if(!u?.id||u.accountStatus!=='ACTIVE')throw Error('Sign In And Verify Your Account First.');};
const apiProductPayload=(p,status)=>({sku:p.sku,name:p.name,brand:p.brand,category:p.category,description:p.description,productType:p.productType,price:Number(p.price),currency:p.currency||'INR',imageUrl:p.imageUrl||null,specs:p.specs||null,status,featured:!!p.featured,comparePrice:p.comparePrice!=null?Number(p.comparePrice):null});
const setApiProductStatus=async(id,status)=>{const p=await call('/admin/products/'+encodeURIComponent(id));return call('/admin/products/'+encodeURIComponent(id),'PUT',apiProductPayload(p,status));};
export const CATEGORIES=[];
let categoriesPromise=null;
export const loadCategories=()=>{if(!categoriesPromise){categoriesPromise=call('/categories').then(rows=>{const names=(Array.isArray(rows)?rows:rows?.content||[]).map(x=>typeof x==='string'?x:x?.name).filter(Boolean);const cleaned=names.includes('Smartphones')?names.filter(n=>n!=='Mobiles'):names;return cleaned;}).catch(()=>[]);}return categoriesPromise;};
export const REPAIR_ISSUES={'Screen / Display':1499,'Battery / Charging':899,'Audio / Connectivity':599,'Software / Performance':499,'Other / Diagnosis':299};
export const resaleEstimate=(original,age,condition)=>{
const factors={Excellent:.8,'Very Good':.7,Good:.6,Fair:.45};
const result=Math.max(0,Number(original)*Math.max(.18,1-Number(age)*.14)*(factors[condition]||.45));
return {min:Math.round(result*.9/100)*100,max:Math.round(result*1.1/100)*100};
};
export const marketApi={
 async profile(u){signed(u);return call('/users/me').then(mapProfile);},
 async saveProfile(u,form){signed(u);if(!form.name?.trim())throw Error('Name Is Required.');return call('/users/me','PUT',{fullName:form.name.trim(),phone:toE164(form.phone)}).then(mapProfile);},
 async kyc(u){signed(u);return call('/kyc/session','POST',{});},
 async applySeller(u){signed(u);return call('/sellers/applications','POST',{});},
 async listings(u){signed(u);return call('/listings/mine');},
 async listDevice(u,form){signed(u);return call('/listings','POST',form);},
 async wishlist(u){if(!u?.roles?.includes('BUYER'))return [];const rows=await call('/wishlist');return (Array.isArray(rows)?rows:rows?.content||[]).map(x=>x.productId??x.id);},
 async toggleWishlist(u,id){signed(u);if(!u?.roles?.includes('BUYER'))throw Error('Buyer Account Required.');const current=await this.wishlist(u);if(current.includes(id))await call('/wishlist/items/'+encodeURIComponent(id),'DELETE');else await call('/wishlist/items','POST',{productId:id});return this.wishlist(u);},
 async offer(u,product,amount){signed(u);return call('/listings/'+encodeURIComponent(product.id)+'/offers','POST',{amount});},
 async inquiries(u){signed(u);return call('/listings/offers/mine');},
 async respond(u,id,action,counter){signed(u);return call('/listings/offers/'+encodeURIComponent(id),'POST',{action,counter});},
 async approveRepair(u,id,approve){signed(u);return call('/repairs/'+encodeURIComponent(id)+'/estimate','POST',{approved:approve});},
 async stores(){return call('/stores').then(rows=>(Array.isArray(rows)?rows:[]).map(mapStore));},
 async offers(){return [];},
 async repairs(u){signed(u);const rows=await call('/repairs/mine');return (Array.isArray(rows)?rows:[]).map(r=>({...r,slot:normalizeSlot(r.slot)}));},
 async bookRepair(u,form){const normalizedForm={...form,slot:normalizeSlot(form.slot)};signed(u);return call('/repairs','POST',normalizedForm);},
 async storeRequest(){throw Error('Store Visit Requests Are Not Available.');},
 async adminData(u,page=0){staff(u);const d={};try{Object.assign(d,await call('/admin/marketplace'));}catch{}
  const products=await call('/admin/products?page='+page+'&size=20&sort=newest');
  const items=await attachAvailability((products?.content||products||[]).map(mapProduct));
  d.catalog=items.filter(p=>p.status!=='INACTIVE').map(p=>({...p,status:'ACTIVE'}));
  d.archivedProducts=items.filter(p=>p.status==='INACTIVE').map(p=>({...p,status:'DELETED'}));
  d.productPage=products?.page??page;d.productTotalPages=products?.totalPages??1;
  try{const customers=await call('/admin/customers?size=100');d.users=(customers?.content||[]).map(c=>({id:c.userId,name:c.fullName,email:c.email,phone:c.phone,accountStatus:c.accountStatus}));}catch{d.users=d.users||[];}
  d.hiddenProducts=[];d.hiddenCategories=[];d.archivedOffers=d.archivedOffers||[];return d;},
 async decision(u,group,id,action,reason=''){staff(u);return call('/admin/marketplace/'+group+'/'+encodeURIComponent(id),'POST',{action,reason});},
 async manage(u,group,id,action,reason=''){staff(u);if(group==='users')return call('/admin/users/'+encodeURIComponent(id)+'/status','POST',{targetStatus:action,reason:reason||'Account status updated by admin'});if(group==='hiddenProducts')return setApiProductStatus(id,action==='SHOW'?'ACTIVE':'INACTIVE');if(group==='hiddenCategories')throw Error('Category Visibility Is Not Supported.');return call('/admin/marketplace/'+group+'/'+encodeURIComponent(id),'POST',{action});},
 async addStore(u,form){staff(u);return call('/admin/stores','POST',{code:null,name:form.name,addressLine1:form.address,city:form.city,workingDays:form.hours,active:true});},
 async saveProduct(u,form,productId){staff(u);const types=['NEW','REFURBISHED'],conditions=['New','Excellent','Very Good','Good','Fair'];const price=Number(form.price),originalPrice=form.originalPrice===''||form.originalPrice==null?price:Number(form.originalPrice),qty=Number(form.stock);
 const categoryOk=!!String(form.category||'').trim();
 if(!form.name?.trim()||!form.brand?.trim()||!form.spec?.trim()||!form.description?.trim()||!form.warranty?.trim()||!categoryOk||!types.includes(form.kind)||!conditions.includes(form.condition)||!Number.isFinite(price)||price<=0||!Number.isFinite(originalPrice)||originalPrice<price||form.stock===''||!Number.isInteger(qty)||qty<0)throw Error('Enter Valid Product Details, Selling Price, Stock And Warranty. Original Price Cannot Be Lower Than Selling Price.');
 const sku=(form.sku||'').trim()||('RC-'+Date.now().toString(36).toUpperCase()+'-'+Math.random().toString(36).slice(2,6).toUpperCase());
 const specs=[form.spec.trim(),form.warranty.trim()?'Warranty: '+form.warranty.trim():''].filter(Boolean).join(' | ');
 const payload={sku,name:form.name.trim(),brand:form.brand.trim(),category:form.category,description:form.description.trim(),productType:form.kind==='NEW'?'NEW':'REFURBISHED',price,currency:'INR',imageUrl:form.imageUrl||null,specs,status:'ACTIVE',featured:!!form.featured,comparePrice:originalPrice>price?originalPrice:null};
 const saved=await call(productId?'/admin/products/'+encodeURIComponent(productId):'/admin/products',productId?'PUT':'POST',payload);
 return mapProduct(saved);},
 async addOffer(u,form,offerId){staff(u);const type=form.type||'PROMOTION',mode=form.mode||'FLAT',code=String(form.code||'').trim().toUpperCase(),amount=Number(form.amount),min=Number(form.min||0),cap=Number(form.cap||0);
 if(!form.title?.trim()||!form.description?.trim()||!['COUPON','PROMOTION','EXCHANGE'].includes(type))throw Error('Title, Description And Campaign Type Are Required.');
 if(form.startsAt&&form.endsAt&&form.startsAt>form.endsAt)throw Error('End Date Must Be On Or After Start Date.');
 if(type==='COUPON'&&(!/^[A-Z0-9_-]{3,24}$/.test(code)||!['FLAT','PERCENT'].includes(mode)||!Number.isFinite(amount)||amount<=0||(mode==='PERCENT'&&amount>100)||!Number.isFinite(min)||min<0||!Number.isFinite(cap)||cap<0))throw Error('Enter A Valid Coupon Code, Discount And Minimum Cart Value.');
 const data={title:form.title.trim(),description:form.description.trim(),type,code:type==='COUPON'?code:'',mode,amount:type==='COUPON'?amount:0,min,cap,startsAt:form.startsAt||'',endsAt:form.endsAt||'',featured:!!form.featured};
 return call(offerId?'/admin/promotions/'+encodeURIComponent(offerId):'/admin/promotions',offerId?'PUT':'POST',data);},
 async deleteProduct(u,id){staff(u);return setApiProductStatus(id,'INACTIVE');},
 async restoreProduct(u,id){staff(u);return setApiProductStatus(id,'ACTIVE');},
 async deleteOffer(u,id){staff(u);return call('/admin/promotions/'+encodeURIComponent(id),'DELETE');},
 async restoreOffer(u,id){staff(u);return call('/admin/promotions/'+encodeURIComponent(id)+'/restore','POST',{});},
 async reviews(productId){return call('/products/'+encodeURIComponent(productId)+'/reviews');},
 async allReviews(){return call('/reviews');},
 async reviewEligibility(u,productId){if(!u?.roles?.includes('BUYER'))return {eligible:false,review:null};return call('/products/'+encodeURIComponent(productId)+'/reviews/eligibility');},
 async saveReview(u,productId,form){signed(u);if(!u.roles?.includes('BUYER'))throw Error('Buyer Account Required.');const rating=Number(form.rating),comment=String(form.comment||'').trim();if(!Number.isInteger(rating)||rating<1||rating>5||comment.length<10||comment.length>1000)throw Error('Choose A Rating From 1 To 5 And Write A Review Of 10–1000 Characters.');return call('/products/'+encodeURIComponent(productId)+'/reviews','PUT',{rating,comment});},
 async moderateReview(u,id,status){staff(u);if(!['PUBLISHED','HIDDEN'].includes(status))throw Error('Invalid Review Status.');return call('/admin/reviews/'+encodeURIComponent(id),'PUT',{status});}
};
