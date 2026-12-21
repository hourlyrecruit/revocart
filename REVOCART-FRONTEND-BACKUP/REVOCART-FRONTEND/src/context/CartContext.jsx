import React,{createContext,useState,useEffect,useRef,useContext} from 'react';
import {AuthContext} from './AuthContext.jsx';
import {commerceApi} from '../services/commerceService.js';
export const CartContext=createContext(null);
const guestKey='revocart.guestCart';
const readGuest=()=>{try{return JSON.parse(localStorage.getItem(guestKey))||[];}catch{return[];}};
const writeGuest=items=>{localStorage.setItem(guestKey,JSON.stringify(items));return items;};
export function CartProvider({children}){
 const {user,loading}=useContext(AuthContext);
 const uid=user?.roles?.includes('BUYER')?user.id:null;
 const [items,setItems]=useState([]),[ready,setReady]=useState(false),[error,setError]=useState('');
 const [owner,setOwner]=useState(null);const latest=useRef([]);const queue=useRef(Promise.resolve());
 useEffect(()=>{if(loading)return;let alive=true;setReady(false);setError('');
  const load=async()=>{
   const guest=readGuest();
   let next=uid?await commerceApi.cart(user):guest;
   next=Array.isArray(next)?next:next.items||[];
   if(uid&&guest.length){const merged=[...next];for(const item of guest){const found=merged.find(i=>i.id===item.id);if(!found)merged.push(item);else found.qty=Math.min(found.stock??1,found.qty+item.qty);}
    next=merged;if(alive){await commerceApi.saveCart(user,next);writeGuest([]);}}
   if(alive){latest.current=next;setItems(next);setOwner(uid);setReady(true);}
  };load().catch(e=>{if(alive){setError(e.message);setItems([]);latest.current=[];setOwner(uid);setReady(true);}});
  return()=>{alive=false;};
 },[uid,loading]);
 const change=next=>{
  if(!ready||owner!==uid){setError('Cart Is Loading. Try Again.');return false;}
  latest.current=next;setItems(next);setError('');
  if(uid){queue.current=queue.current.catch(()=>{}).then(()=>commerceApi.saveCart(user,next)).catch(e=>{setError(e.message);throw e;});queue.current.catch(()=>{});}
  else writeGuest(next);
  return true;
 };
 const addToCart=p=>{const found=latest.current.find(i=>i.id===p.id);const stock=p.stock??1;if(stock<=0||(found?.qty||0)>=stock){setError('Only '+stock+' Unit(s) Available.');return false;}return change(found?latest.current.map(i=>i.id===p.id?{...i,price:p.price,stock,qty:i.qty+1}:i):[...latest.current,{...p,qty:1,stock}]);};
 const updateQty=(id,qty)=>{const item=latest.current.find(i=>i.id===id);if(!item||!Number.isInteger(qty)||qty<1||qty>item.stock)return false;return change(latest.current.map(i=>i.id===id?{...i,qty}:i));};
 const removeFromCart=id=>change(latest.current.filter(i=>i.id!==id));
 const clearCart=()=>change([]);
 const sync=async()=>{await queue.current;};
 const visible=owner===uid?items:[];
 return <CartContext.Provider value={{items:visible,ready:ready&&owner===uid,error,addToCart,updateQty,removeFromCart,clearCart,sync,totalCount:visible.reduce((n,i)=>n+i.qty,0),total:visible.reduce((n,i)=>n+i.qty*i.price,0)}}>{children}</CartContext.Provider>;
}
