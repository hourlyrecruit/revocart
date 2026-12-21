import { apiRequest, getAccessToken, getRefreshToken, setAccessToken, setRefreshToken } from './apiClient.js';

export const strongPassword=password=>typeof password==='string'&&password.length>=12&&/[A-Z]/.test(password)&&/[a-z]/.test(password)&&/\d/.test(password)&&/[^A-Za-z0-9]/.test(password);
const readLocal=(key,fallback)=>{try{return JSON.parse(localStorage.getItem(key))??fallback;}catch{return fallback;}};
const writeLocal=(key,value)=>{localStorage.setItem(key,JSON.stringify(value));return value;};
const request=(path,method='GET',body,headers)=>apiRequest(path,{method,...(body===undefined?{}:{body:JSON.stringify(body)}),headers});
const privileged=u=>u?.roles?.some(r=>['ADMIN','SUPER_ADMIN'].includes(r));
const buyer=u=>{if(!u?.roles?.includes('BUYER')||u.accountStatus!=='ACTIVE')throw Error('Please Sign In And Verify Your Buyer Account.');};
const admin=u=>{if(!privileged(u))throw Error('Administrator Access Required.');};
export const mapUser=u=>u?{...u,id:u.userId??u.id,userId:u.userId??u.id,name:u.fullName??u.name??'',roles:(u.roles||[]).map(r=>String(r).toUpperCase()),accountStatus:u.accountStatus??'ACTIVE'}:null;
const mapAuth=data=>data?.accessToken?{accessToken:data.accessToken,refreshToken:data.refreshToken,expiresInSeconds:data.expiresInSeconds,user:mapUser({...data.user,accountStatus:'ACTIVE'})}:data;
const CATEGORY_ART={Smartphones:'phone',Mobiles:'phone',Laptops:'laptop',Audio:'headphones',Headphones:'headphones',Tablets:'tablet',Smartwatches:'watch',Cameras:'camera',Gaming:'console',Accessories:'earbuds'};
const categoryArt=category=>CATEGORY_ART[category]||'';
export const mapProduct=p=>{if(!p)return p;const rawSpec=p.spec||p.specs||'';const warrantyMatch=typeof rawSpec==='string'?rawSpec.match(/(?:^|\|)\s*Warranty:\s*([^|]+)/i):null;const cleanSpec=warrantyMatch?rawSpec.replace(/\s*\|\s*Warranty:\s*[^|]+/i,'').replace(/^\s*Warranty:\s*[^|]+\s*\|?\s*/i,'').trim():rawSpec;const formattedSpec=typeof cleanSpec==='string'?cleanSpec.split('|').map(s=>s.trim()).filter(Boolean).join(' · '):cleanSpec;const compare=p.comparePrice??p.originalPrice;return {...p,id:p.id,brand:p.brand||p.seller||'',condition:p.condition||(p.productType==='REFURBISHED'?'Refurbished':p.productType==='NEW'?'New':undefined),price:Number(p.price),originalPrice:compare!=null?Number(compare):undefined,stock:p.stock??0,kind:p.kind||p.productType||'NEW',seller:p.seller||'RevoCart',warranty:p.warranty||warrantyMatch?.[1]?.trim()||'Standard Warranty',spec:formattedSpec,art:p.art||categoryArt(p.category)};};
export const attachAvailability=async items=>{if(!items?.length)return items||[];const ids=[...new Set(items.map(p=>p.id).filter(Boolean))];if(!ids.length)return items;try{const avail=await request('/inventory/availability?productIds='+ids.map(encodeURIComponent).join(','));const byId=new Map((Array.isArray(avail)?avail:[]).map(a=>[a.catalogProductId,a]));return items.map(p=>{const a=byId.get(p.id);return a?{...p,stock:a.availableUnits??p.stock,purchasable:a.purchasable}:p;});}catch{return items;}};
const loadCatalog=async(params={})=>{const query=new URLSearchParams();const add=(k,v)=>{if(v!==undefined&&v!==null&&v!=='')query.set(k,v);};add('query',params.query);add('category',params.category);add('brand',params.brand);add('productType',params.productType??params.kind);add('sort',params.sort==='low'?'priceAsc':params.sort==='high'?'priceDesc':params.sort);add('page',params.page);add('size',params.size??50);const suffix=query.toString();const r=await request('/products'+(suffix?'?'+suffix:''));return attachAvailability((r?.content||r||[]).map(mapProduct));};
const num=v=>v==null?0:Number(v);
const mapCartItem=i=>({id:i.productId??i.id,cartItemId:i.id,productId:i.productId??i.id,name:i.name,brand:i.brand||'',imageUrl:i.imageUrl,kind:i.productType||'NEW',productType:i.productType,condition:i.condition||(i.productType==='NEW'?'New':i.productType==='REFURBISHED'?'Refurbished':'Used'),price:num(i.unitPrice??i.price),qty:i.quantity??i.qty??1,stock:i.stock??99,seller:i.seller||'RevoCart',warranty:i.warranty||'Standard Warranty',spec:i.spec||i.specs||'',art:i.art});
const toBackendAddress=a=>a?{fullName:a.name||a.fullName||'',phone:a.phone||'',line1:a.line||a.line1||'',line2:a.line2||null,city:a.city||'',state:a.state||'',pincode:a.pin||a.pincode||''}:null;
const mapOrder=(o)=>{if(!o)return null;const sa=o.shippingAddress||{};const created=o.createdAt||new Date().toISOString();const items=(o.items||[]).map(i=>({id:i.productId??i.id,orderItemId:i.id,productId:i.productId??i.id,categoryId:i.categoryId??null,name:i.name,price:num(i.unitPrice??i.price),qty:i.quantity??i.qty??1,lineTotal:num(i.lineTotal),imageUrl:i.imageUrl,kind:i.productType||'NEW',condition:i.productType==='NEW'?'New':'Refurbished',art:i.art}));const paymentStatus=o.paymentStatus||(o.status==='PENDING_PAYMENT'?'PENDING':o.status==='CANCELLED'?'CANCELLED':'PAID');const hasPendingRefund=paymentStatus==='REFUND_PENDING'||paymentStatus==='PENDING_REFUND'||(Array.isArray(o.payments)&&o.payments.some(p=>{const s=String(p?.status||'').toUpperCase();return s.includes('REFUND')&&s.includes('PENDING');}))||(Array.isArray(o.refunds)&&o.refunds.some(r=>String(r?.status||'').toUpperCase().includes('PENDING')))||(Array.isArray(o.cancellations)&&o.cancellations.some(c=>String(c?.status||'').toUpperCase()==='REFUND_PENDING'))||(o.status==='CANCELLED'&&(paymentStatus==='PAID'||o.paid===true))||o.status==='RETURN_REQUESTED'||o.status==='RETURNED';const refundStatus=o.refundStatus||(o.status==='REFUNDED'?'REFUNDED':(hasPendingRefund?'PENDING':'NOT_REQUESTED'));return {...o,id:o.id,orderNumber:o.orderNumber,ref:o.orderNumber||o.id,orderRef:o.orderNumber||o.id,buyerId:o.userId,buyerName:o.buyerName||'',items,address:{name:sa.fullName||'',line:sa.line1||'',city:sa.city||'',state:sa.state||'',pin:sa.pincode||'',phone:sa.phone||''},history:(o.timeline||o.history||[]).map(t=>({status:t.toStatus??t.status,note:t.note||'',time:t.occurredAt??t.time??created})),paymentMethod:o.paymentMethod||(paymentStatus==='PENDING_COD'?'COD':paymentStatus==='PENDING'?'Pending':'—'),paymentStatus,refundStatus,eta:new Date(Date.parse(created)+5*86400000).toISOString(),createdAt:created};};

export const authApi={
 async login(credentials){
  const data=await request('/auth/login','POST',{identifier:credentials.email||credentials.identifier,password:credentials.password});
  const mapped=mapAuth(data);
  if(mapped?.accessToken){
   setAccessToken(mapped.accessToken);setRefreshToken(mapped.refreshToken);
   try{const profile=await request('/users/me');mapped.user=mapUser({...profile,roles:mapped.user?.roles||profile.roles});}catch{}
  }
  return mapped;
 },
 async register(data){
  const email=String(data.email||'').trim();
  await request('/auth/register','POST',{fullName:String(data.name||data.fullName||'').trim(),email,password:data.password,requestedRole:'BUYER'});
  const otp=await request('/auth/otp/request','POST',{target:email,channel:'EMAIL',purpose:'REGISTRATION'});
  return {devCode:otp?.devCode||''};
 },
 async resendRegistration(email){
  const r=await request('/auth/otp/request','POST',{target:String(email||'').trim(),channel:'EMAIL',purpose:'REGISTRATION'});
  return {devCode:r?.devCode||''};
 },
 async verify(email,code){return request('/auth/otp/verify','POST',{target:email,purpose:'REGISTRATION',otpCode:code});},
 async forgot(email){const r=await request('/auth/password-reset/request','POST',{email});return {devCode:r?.devCode||''};},
 async reset(email,code,password){return request('/auth/password-reset/confirm','POST',{target:email,otpCode:code,newPassword:password});},
 async session(){
  if(!getAccessToken()&&!getRefreshToken())return {user:null};
  try{const profile=await request('/users/me');return {user:mapUser(profile)};}catch{return {user:null};}
 },
 async logout(){
  const refreshToken=getRefreshToken();
  try{await request('/auth/logout','POST',{refreshToken,revokeAllSessions:false});}catch{}
 }
};

export const commerceApi={
 addresses:(user)=>Promise.resolve(readLocal('revocart.addresses.'+user.id,[])),
 deliveryOptions:()=>Promise.resolve([{id:'standard',label:'Standard Delivery',fee:0,days:5}]),
 saveAddress:(user,address)=>Promise.resolve(writeLocal('revocart.addresses.'+user.id,[...readLocal('revocart.addresses.'+user.id,[]).filter(a=>JSON.stringify(a)!==JSON.stringify(address)),address])),
 cart:(user)=>request('/carts').then(r=>attachAvailability((Array.isArray(r)?r:r?.items||[]).map(mapCartItem))),
 saveCart:(user,items)=>(async()=>{await request('/carts','DELETE');for(const i of items||[])await request('/carts/items','POST',{productId:i.id,quantity:i.qty});return request('/carts').then(r=>attachAvailability((r?.items||[]).map(mapCartItem)));})(),
 async quote(user,items,delivery,address,coupon='',fulfillment='DELIVERY',storeId=null,pickupContact={}){
  buyer(user);
  const q=new URLSearchParams();
  q.set('fulfillmentMode',fulfillment||'DELIVERY');
  if(coupon)q.set('couponCode',coupon);
  if(address?.state)q.set('state',address.state);
  if(address?.city)q.set('city',address.city);
  if(address?.pin)q.set('pincode',address.pin);
  if(storeId)q.set('storeId',storeId);
  const preview=await request('/checkout/preview?'+q.toString());
  return {...preview,subtotal:preview.subtotal,shipping:preview.shippingFee,total:preview.total,tax:preview.taxAmount??0,discount:(Number(preview.discountAmount||0)+Number(preview.couponDiscountAmount||0)),coupon:preview.couponCode||coupon,fulfillmentMode:preview.fulfillmentMode||fulfillment,storeId:storeId,pickupContactName:pickupContact?.name,pickupContactPhone:pickupContact?.phone,address:{name:address?.name||'',phone:address?.phone||'',line:address?.line||'',city:address?.city||'',state:address?.state||'',pin:address?.pin||''},items:(preview.items||[]).map(mapCartItem)};
 },
 async place(user,draft,method,requestId){
  buyer(user);
  const o=await request('/checkout/orders','POST',{shippingAddress:toBackendAddress(draft.address),couponCode:draft.coupon||draft.couponCode||null,fulfillmentMode:draft.fulfillmentMode||'DELIVERY',storeId:draft.storeId||null,paymentMethod:method,pickupContactName:draft.pickupContactName||draft.pickupContact?.name||null,pickupContactPhone:draft.pickupContactPhone||draft.pickupContact?.phone||null},{'Idempotency-Key':requestId});
  const pay=await request('/payments','POST',{orderId:o.id,method});
  return {...mapOrder(o),gatewayOrderId:pay.gatewayOrderId,paymentId:pay.id,razorpayKeyId:pay.razorpayKeyId,paymentAmount:pay.amount};
 },
 list:(user,all=false)=>{if(all)admin(user);else buyer(user);const mapList=r=>Array.isArray(r)?r.map(mapOrder):{...r,content:(r.content||[]).map(mapOrder)};return request(all?'/admin/orders':'/orders').then(mapList);},
 async action(user,orderId,action,reason=''){
  const isAdmin=privileged(user);if(!isAdmin)buyer(user);
  if(action==='CANCEL'){
   if(isAdmin)return request('/admin/orders/'+encodeURIComponent(orderId)+'/status','POST',{targetStatus:'CANCELLED',note:reason||'Cancelled by admin'}).then(mapOrder);
   return request('/orders/'+encodeURIComponent(orderId)+'/cancel','POST').then(mapOrder);
  }
  if(action==='ADVANCE'&&isAdmin){
   const current=await request('/admin/orders/'+encodeURIComponent(orderId));
   const next=({CONFIRMED:'PACKED',PACKED:'SHIPPED',SHIPPED:'DELIVERED'}[current?.status]);
   if(!next)throw Error('No Further Delivery Update Available.');
   return request('/admin/orders/'+encodeURIComponent(orderId)+'/status','POST',{targetStatus:next,note:reason||'Advanced by admin'}).then(mapOrder);
  }
  throw Error('This Action Is Not Available.');
 },
 products:()=>loadCatalog(),
 catalog:(params={})=>loadCatalog(params),
 product:(id)=>request('/products/'+encodeURIComponent(id)).then(p=>attachAvailability([mapProduct(p)]).then(list=>list[0])),
 search:(q)=>loadCatalog({query:q,size:50}),
 stores:()=>request('/stores').then(r=>r?.content||r||[]),
 deliverySlots:()=>Promise.resolve([]),
 addToCart:(user,item)=>request('/carts/items','POST',{productId:item.id,quantity:item.qty}).then(r=>(r?.items||[]).map(mapCartItem)),
 updateCart:(user,itemId,qty)=>request('/carts/items/'+encodeURIComponent(itemId),'PATCH',{quantity:qty}).then(r=>(r?.items||[]).map(mapCartItem)),
 removeCart:(user,itemId)=>request('/carts/items/'+encodeURIComponent(itemId),'DELETE').then(r=>(r?.items||[]).map(mapCartItem)),
 clearCart:(user)=>request('/carts').then(r=>{(r?.items||[]).forEach(i=>request('/carts/items/'+encodeURIComponent(i.id),'DELETE'));return[];}),
 checkoutPreview:(user,body)=>request('/checkout/preview?fulfillmentMode='+(body.fulfillmentMode||'DELIVERY')+'&shippingMethod='+(body.shippingMethod||'standard')),
 placeOrder:(user,body)=>request('/checkout/orders','POST',{fulfillmentMode:body.fulfillmentMode,shippingMethod:body.shippingMethod,shippingAddress:toBackendAddress(body.shippingAddress),couponCode:body.couponCode,storeId:body.storeId,paymentMethod:body.paymentMethod,pickupContactName:body.pickupContactName,pickupContactPhone:body.pickupContactPhone}),
 orders:(user)=>request('/orders').then(r=>r?.content||r||[]),
 order:(user,id)=>request('/orders/'+encodeURIComponent(id)).then(mapOrder),
 invoice:(user,orderId)=>request('/orders/'+encodeURIComponent(orderId)+'/invoice'),
 cancelItems:(user,orderId,body)=>request('/orders/'+encodeURIComponent(orderId)+'/cancel-items','POST',body),
 payments:(user,params={})=>{const q=new URLSearchParams();const add=(k,v)=>{if(v!==undefined&&v!==null&&v!=='')q.set(k,v);};add('status',params.status);add('page',params.page??0);add('size',params.size??20);const suffix=q.toString();return request('/payments'+(suffix?'?'+suffix:'')).then(r=>r?.content||r||[]);},
 payment:(user,id)=>request('/payments/'+encodeURIComponent(id)),
 paymentRefunds:(user,paymentId)=>request('/payments/'+encodeURIComponent(paymentId)+'/refunds'),
 adminPayments:(user,params={})=>{const q=new URLSearchParams();const add=(k,v)=>{if(v!==undefined&&v!==null&&v!=='')q.set(k,v);};add('type',params.type);add('status',params.status);add('query',params.query);add('page',params.page??0);add('size',params.size??20);const suffix=q.toString();return request('/admin/payments'+(suffix?'?'+suffix:''));},
 adminRefunds:(user,params={})=>{const q=new URLSearchParams();const add=(k,v)=>{if(v!==undefined&&v!==null&&v!=='')q.set(k,v);};add('status',params.status);add('paymentId',params.paymentId);add('page',params.page??0);add('size',params.size??20);const suffix=q.toString();return request('/admin/payments/refunds'+(suffix?'?'+suffix:''));},
 adminCreateRefund:(user,paymentId,body={},idempotencyKey)=>request('/admin/payments/'+encodeURIComponent(paymentId)+'/refunds','POST',body,idempotencyKey?{'Idempotency-Key':idempotencyKey}:undefined),
 adminUpdateRefundStatus:(user,refundId,body)=>request('/admin/payments/refunds/'+encodeURIComponent(refundId)+'/status','PATCH',body),
 adminPaymentAudit:(user,paymentId,params={})=>{const q=new URLSearchParams();const add=(k,v)=>{if(v!==undefined&&v!==null&&v!=='')q.set(k,v);};add('page',params.page??0);add('size',params.size??50);const suffix=q.toString();return request('/admin/payments/audit'+(paymentId?'?paymentId='+encodeURIComponent(paymentId):'')+(suffix?'&'+suffix:''));},
 adminReconciliation:(user,from,to)=>{const q=new URLSearchParams();if(from)q.set('from',from);if(to)q.set('to',to);const suffix=q.toString();return request('/admin/payments/reconciliation'+(suffix?'?'+suffix:''));},
 createPayment:(user,body)=>request('/payments','POST',body),
 verifyPayment:(user,paymentId,body={})=>request('/payments/'+encodeURIComponent(paymentId)+'/verify','POST',{razorpayOrderId:body.razorpayOrderId,razorpayPaymentId:body.razorpayPaymentId,razorpaySignature:body.razorpaySignature}),
 listReturns:(user,page=0,size=20)=>request('/returns?page='+page+'&size='+size),
 getReturn:(user,id)=>request('/returns/'+encodeURIComponent(id)),
 createReturn:(user,body)=>request('/returns','POST',body),
 cancelReturn:(user,id)=>request('/returns/'+encodeURIComponent(id)+'/cancel','POST'),
 supportTickets:(user,status,page=0,size=10)=>{const q=new URLSearchParams();if(status)q.set('status',status);q.set('page',page);q.set('size',size);return request('/support/tickets?'+q.toString());},
 supportTicket:(user,id)=>request('/support/tickets/'+encodeURIComponent(id)),
 createSupportTicket:(user,body)=>request('/support/tickets','POST',body),
 addSupportMessage:(user,id,message)=>request('/support/tickets/'+encodeURIComponent(id)+'/messages','POST',{message}),
 warrantyEntitlements:(user)=>request('/warranty/entitlements'),
 warrantyClaims:(user,page=0,size=20)=>request('/warranty/claims?page='+page+'&size='+size),
 warrantyClaim:(user,id)=>request('/warranty/claims/'+encodeURIComponent(id)),
 createWarrantyClaim:(user,body)=>request('/warranty/claims','POST',body),
 notificationPreferences:(user)=>request('/notifications/preferences'),
 analyticsOverview:()=>request('/admin/analytics/overview'),
 analyticsSection:(name)=>request('/admin/analytics/'+encodeURIComponent(name)),
 businessReport:(type,params={})=>{const q=new URLSearchParams();const add=(k,v)=>{if(v!==undefined&&v!==null&&v!=='')q.set(k,v);};add('from',params.from);add('to',params.to);add('categoryId',params.categoryId);add('storeId',params.storeId);add('persist',params.persist);const suffix=q.toString();return request('/admin/reports/'+encodeURIComponent(type)+(suffix?'?'+suffix:''));},
 reportHistory:(params={})=>{const q=new URLSearchParams();const add=(k,v)=>{if(v!==undefined&&v!==null&&v!=='')q.set(k,v);};add('reportType',params.reportType);add('page',params.page??0);add('size',params.size??20);const suffix=q.toString();return request('/admin/reports/snapshots/history'+(suffix?'?'+suffix:''));},
 saveNotificationPreference:(user,body)=>request('/notifications/preferences','PUT',body),
 shipments:(user,orderId)=>request('/orders/'+encodeURIComponent(orderId)+'/shipments'),
 shippingQuote:(user,body)=>request('/pricing/shipping/quote','POST',body),
 applyCoupon:(user,body)=>request('/coupons/apply','POST',body),
 listCoupons:()=>request('/admin/promotions/coupons'),
 createCoupon:(user,body)=>request('/admin/promotions/coupons','POST',body),
 updateCoupon:(user,id,body)=>request('/admin/promotions/coupons/'+encodeURIComponent(id),'PUT',body),
 deleteCoupon:(user,id)=>request('/admin/promotions/coupons/'+encodeURIComponent(id),'DELETE'),
 listTaxConfigs:()=>request('/admin/pricing/tax-configurations'),
 saveTaxConfig:(user,body)=>request('/admin/pricing/tax-configurations','POST',body),
 setTaxActive:(user,id,active)=>request('/admin/pricing/tax-configurations/'+encodeURIComponent(id)+'/active','PATCH',{active}),
 listShippingZones:()=>request('/admin/pricing/shipping-zones'),
 saveShippingZone:(user,body)=>request('/admin/pricing/shipping-zones','POST',body),
 listShippingRates:()=>request('/admin/pricing/shipping-rates'),
 saveShippingRate:(user,body)=>request('/admin/pricing/shipping-rates','POST',body),
 listPromotionRules:()=>request('/admin/promotions/rules'),
 savePromotionRule:(user,body)=>request('/admin/promotions/rules','POST',body),
 setPromotionRuleActive:(user,id,active)=>request('/admin/promotions/rules/'+encodeURIComponent(id)+'/active','PATCH',{active}),
 getGstRegistration:()=>request('/admin/pricing/gst-configuration'),
 saveGstRegistration:(user,body)=>request('/admin/pricing/gst-configuration','PUT',body),
 promotions:()=>Promise.resolve([]),
 activeOffer:()=>Promise.resolve(null),
 couponDiscount:(code,subtotal)=>request('/coupons/discount?code='+encodeURIComponent(code)+'&subtotal='+subtotal),
 ownShipments:(user,orderId)=>request('/orders/'+encodeURIComponent(orderId)+'/shipments'),
 ownInvoice:(user,orderId)=>request('/orders/'+encodeURIComponent(orderId)+'/invoice'),
 createShipment:(user,orderId,body)=>request('/admin/orders/'+encodeURIComponent(orderId)+'/shipments','POST',body),
 issueInvoice:(user,orderId)=>request('/admin/orders/'+encodeURIComponent(orderId)+'/invoice','POST'),
 gstReport:(user)=>request('/admin/gst/reports/summary'),
 ownCancelItems:(user,orderId,body)=>request('/orders/'+encodeURIComponent(orderId)+'/cancel-items','POST',body),
 ownOrder:(user,id)=>request('/orders/'+encodeURIComponent(id)).then(mapOrder),
 adminOrder:(user,id)=>request('/admin/orders/'+encodeURIComponent(id)).then(mapOrder),
 adminAdvance:(user,orderId,targetStatus,note='')=>request('/admin/orders/'+encodeURIComponent(orderId)+'/status','POST',{targetStatus,note}).then(mapOrder),
 adminStatus:(user,orderId,body)=>request('/admin/orders/'+encodeURIComponent(orderId)+'/status','POST',body).then(mapOrder),
 adminShipments:(user,orderId)=>request('/admin/orders/'+encodeURIComponent(orderId)+'/shipments'),
 adminCancellations:(user,orderId)=>request('/admin/orders/'+encodeURIComponent(orderId)+'/cancellations'),
 adminCancelItems:(user,orderId,body)=>request('/admin/orders/'+encodeURIComponent(orderId)+'/cancel-items','POST',body),
 updateShipment:(user,shipmentId,body)=>request('/admin/orders/shipments/'+encodeURIComponent(shipmentId)+'/status','POST',body),
 retryRefund:(user,cancellationId)=>request('/admin/orders/cancellations/'+encodeURIComponent(cancellationId)+'/refund','POST'),
 cancelInvoice:(user,invoiceId,reason)=>request('/admin/invoices/'+encodeURIComponent(invoiceId)+'/cancel','POST',{reason}),
 creditNote:(user,invoiceId,body)=>request('/admin/invoices/'+encodeURIComponent(invoiceId)+'/credit-notes','POST',body),
 debitNote:(user,invoiceId,body)=>request('/admin/invoices/'+encodeURIComponent(invoiceId)+'/debit-notes','POST',body),
 adminInvoice:(user,orderId)=>request('/admin/orders/'+encodeURIComponent(orderId)+'/invoice'),
 mapOrder:mapOrder,
 inventoryStats:(user)=>request('/admin/inventory/stats'),
 listInventoryDevices:(user,params={})=>{const q=new URLSearchParams();const add=(k,v)=>{if(v!==undefined&&v!==null&&v!=='')q.set(k,v);};add('status',params.status);add('sourceType',params.sourceType);add('conditionGrade',params.conditionGrade);add('warehouseId',params.warehouseId);add('catalogProductId',params.catalogProductId);add('query',params.query);add('page',params.page??0);add('size',params.size??20);const suffix=q.toString();return request('/admin/inventory/devices'+(suffix?'?'+suffix:'')).then(r=>r?.content||r||[]);},
 getInventoryDevice:(user,id)=>request('/admin/inventory/devices/'+encodeURIComponent(id)),
 createSupplierStock:(user,body)=>request('/admin/inventory/supplier-stock','POST',body),
 inspectDevice:(user,id,body)=>request('/admin/inventory/devices/'+encodeURIComponent(id)+'/inspection','POST',body),
 qualityCheckDevice:(user,id,body)=>request('/admin/inventory/devices/'+encodeURIComponent(id)+'/quality-checks','POST',body),
 startRefurbishment:(user,id,body={})=>request('/admin/inventory/devices/'+encodeURIComponent(id)+'/refurbishment/start','POST',body),
 completeRefurbishment:(user,id,body={})=>request('/admin/inventory/devices/'+encodeURIComponent(id)+'/refurbishment/complete','POST',body),
 approveDevice:(user,id,body={})=>request('/admin/inventory/devices/'+encodeURIComponent(id)+'/approve','POST',body),
 scrapDevice:(user,id,body={})=>request('/admin/inventory/devices/'+encodeURIComponent(id)+'/scrap','POST',body),
 moveDevice:(user,id,body)=>request('/admin/inventory/devices/'+encodeURIComponent(id)+'/move','POST',body),
 listWarehouses:(user)=>request('/admin/inventory/warehouses').then(r=>r?.content||r||[]),
 createWarehouse:(user,body)=>request('/admin/inventory/warehouses','POST',body),
 mapWarehouseStore:(user,id,body)=>request('/admin/inventory/warehouses/'+encodeURIComponent(id)+'/store-mapping','POST',body),
 listStock:(user,params={})=>{const q=new URLSearchParams();const add=(k,v)=>{if(v!==undefined&&v!==null&&v!=='')q.set(k,v);};add('catalogProductId',params.catalogProductId);add('warehouseId',params.warehouseId);add('storeId',params.storeId);const suffix=q.toString();return request('/admin/inventory/stock'+(suffix?'?'+suffix:'')).then(r=>r?.content||r||[]);},
 lowStock:(user,params={})=>{const q=new URLSearchParams();const add=(k,v)=>{if(v!==undefined&&v!==null&&v!=='')q.set(k,v);};add('storeId',params.storeId);const suffix=q.toString();return request('/admin/inventory/stock/low-stock'+(suffix?'?'+suffix:'')).then(r=>r?.content||r||[]);},
 createStockReceipt:(user,body)=>request('/admin/inventory/stock/receipts','POST',body),
 adjustStock:(user,body)=>request('/admin/inventory/stock/adjustments','POST',body),
 transferStock:(user,body)=>request('/admin/inventory/stock/transfers','POST',body),
 setStockThreshold:(user,body)=>request('/admin/inventory/stock/thresholds','PUT',body),
 getProductConfig:(user,productId)=>request('/admin/inventory/stock/product-configs/'+encodeURIComponent(productId)),
 setProductConfig:(user,productId,body)=>request('/admin/inventory/stock/product-configs/'+encodeURIComponent(productId),'PUT',body),
 inventoryAvailability:(catalogProductId,storeId)=>request('/inventory/availability/'+encodeURIComponent(catalogProductId)+(storeId?'?storeId='+encodeURIComponent(storeId):'')),
 batchInventoryAvailability:(productIds,storeId)=>request('/inventory/availability?productIds='+(Array.isArray(productIds)?productIds.map(encodeURIComponent).join(','):productIds)+(storeId?'&storeId='+encodeURIComponent(storeId):'')),
};
export const inventoryApi = commerceApi;
