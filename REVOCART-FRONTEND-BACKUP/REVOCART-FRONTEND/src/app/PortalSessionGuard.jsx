import React,{useEffect,useLayoutEffect,useRef} from 'react';
import {useLocation,useNavigate} from 'react-router-dom';
import {customerReturn,locationTarget} from '../utils/authNavigation.js';
import {useAuth} from '../hooks/useAuth.js';
const key='revocart.portal-session';
const isAdminPath=p=>p==='/admin'||p.startsWith('/admin/')||p==='/reports';
const isSellerPath=p=>p==='/seller'||p.startsWith('/seller/')||p==='/kyc'||p==='/customer';
export default function PortalSessionGuard({children}){
 const {user,loading,logout}=useAuth(),location=useLocation(),{pathname}=location,navigate=useNavigate(),busy=useRef(false);
 const admin=!!user?.roles?.some(r=>['ADMIN','SUPER_ADMIN'].includes(r));
 let previous=null;try{previous=JSON.parse(sessionStorage.getItem(key)||'null');}catch{}
 const previousSeller=previous?.id===user?.id&&previous?.portal==='seller';
 const leaving=!!user&&(admin?!isAdminPath(pathname)&&pathname!=='/staff-access'&&pathname!=='/staff-access/forgot':previousSeller&&!isSellerPath(pathname));
 useEffect(()=>{
  if(loading)return;
  if(!user){sessionStorage.removeItem(key);busy.current=false;return;}
  if(leaving&&!busy.current){busy.current=true;sessionStorage.removeItem(key);navigate(admin?'/staff-access':'/login',{replace:true,state:{portalExit:true,...(!admin?{from:customerReturn(locationTarget(location))}:{})}});logout().catch(()=>{}).finally(()=>{busy.current=false;});return;}
  if(!admin&&pathname==='/seller')sessionStorage.setItem(key,JSON.stringify({id:user.id,portal:'seller'}));
 },[loading,user?.id,admin,pathname,leaving]);
 useLayoutEffect(()=>{
  if(loading||!user||admin)return;
  if(isSellerPath(pathname))sessionStorage.setItem(key,JSON.stringify({id:user.id,portal:'seller'}));
 },[loading,user?.id,admin,pathname]);
 if(leaving)return <main className="container commerce-main" role="status">Signing Out Securely...</main>;
 return children;
}
