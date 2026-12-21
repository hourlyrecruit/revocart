import React,{useRef,useState} from 'react';
import {Link,useLocation,useNavigate} from 'react-router-dom';
import {Wallet,Smartphone,CreditCard,Globe,Banknote,ShieldCheck} from 'lucide-react';
import {useCart} from '../../../hooks/useCart.js';
import {useAuth} from '../../../hooks/useAuth.js';
import CommerceLayout,{Alert,Empty,PriceSummary} from '../../../components/common/CommerceLayout.jsx';
import {commerceApi} from '../../../services/commerceService.js';
import {money} from '../../../constants/commerceData.js';
import './PaymentPage.css';
const METHODS=[{id:'UPI',label:'UPI Payment',icon:Smartphone},{id:'CARD',label:'Card Payment',icon:CreditCard},{id:'NETBANKING',label:'Net Banking',icon:Globe},{id:'WALLET',label:'Wallet',icon:Wallet},{id:'COD',label:'Cash On Delivery',icon:Banknote}];
function loadRazorpay(){return new Promise(resolve=>{if(window.Razorpay)return resolve(true);const s=document.createElement('script');s.src='https://checkout.razorpay.com/v1/checkout.js';s.onload=()=>resolve(true);s.onerror=()=>resolve(false);document.body.appendChild(s);});}
export default function PaymentPage(){
 const {state}=useLocation(),quote=state?.quote,{user}=useAuth(),cart=useCart(),nav=useNavigate();
 const [method,setMethod]=useState('UPI'),[busy,setBusy]=useState(false),[error,setError]=useState('');
 const lock=useRef(false);
 const submit=async e=>{
  e.preventDefault();if(lock.current)return;lock.current=true;setBusy(true);setError('');
  try{
   await cart.sync();
   if(JSON.stringify(cart.items.map(i=>[i.id,i.qty]))!==JSON.stringify(quote.items.map(i=>[i.id,i.qty])))throw Error('Cart Changed. Return To Checkout.');
   const order=await commerceApi.place(user,quote,method,state.requestId,false);
   if(method!=='COD'&&order.gatewayOrderId){
    const ok=await loadRazorpay();
    if(!ok)throw Error('Could Not Load Payment Gateway.');
    const rzp=new window.Razorpay({
     key:order.razorpayKeyId||'',
     amount:Math.round((order.paymentAmount||quote.total)*100),
     currency:'INR',
     name:'RevoCart',
     order_id:order.gatewayOrderId,
     handler:async (resp)=>{
      try{
       await commerceApi.verifyPayment(user,order.paymentId,{razorpayOrderId:resp.razorpay_order_id,razorpayPaymentId:resp.razorpay_payment_id,razorpaySignature:resp.razorpay_signature});
       cart.clearCart();nav('/orders/'+order.id,{replace:true,state:{placed:true}});
      }catch(err){setError(err.message);setBusy(false);lock.current=false;}
     },
     modal:{ondismiss:()=>{setBusy(false);lock.current=false;setError('Payment Cancelled.');}}
    });
    rzp.open();
    return;
   }
   cart.clearCart();nav('/orders/'+order.id,{replace:true,state:{placed:true}});
  }catch(e){setError(e.message);setBusy(false);lock.current=false;}finally{if(method==='COD'){setBusy(false);lock.current=false;}}
 };
 return <CommerceLayout pageClass="payment-page" title="Payment" subtitle="Review The Validated Price Before Placing Your Order" step={3}><Alert error={error}/>{!quote?<Empty title="Complete Checkout First" detail="We Need Your Validated Order Summary." to="/checkout" cta="Go To Checkout"/>:<form className="checkout-grid" onSubmit={submit}><div className="panel"><h2><ShieldCheck size={22}/> Choose Payment Method</h2>{METHODS.map(m=>{const Icon=m.icon;return <label key={m.id} className={'option-card '+(method===m.id?'selected':'')}><input type="radio" name="payment" checked={method===m.id} onChange={()=>setMethod(m.id)}/><Icon size={25}/><span><strong>{m.label}</strong></span></label>;})}<p>Payment Status Must Be Confirmed By The Server.</p><h3>Deliver To</h3><p>{quote.address?.name}, {quote.address?.line}, {quote.address?.city} – {quote.address?.pin}</p><Link to="/checkout" className="text-link">Change Address</Link></div><PriceSummary subtotal={quote.subtotal} shipping={quote.shipping} tax={quote.tax} discount={quote.discount} total={quote.total} title="Final Order Summary"><button disabled={busy||!cart.ready} className="primary-button full">{busy?'Processing...':method==='COD'?'Place Order':'Pay '+money(quote.total)}</button><small>Your Payment Provider Will Complete The Payment.</small></PriceSummary></form>}</CommerceLayout>;
}