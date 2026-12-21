import React,{createContext,useState,useEffect} from 'react';
import {authApi} from '../services/commerceService.js';
import {setAccessToken,setRefreshToken} from '../services/apiClient.js';
export const AuthContext=createContext(null);
const normalizeRoles=incoming=>(incoming?.roles||[incoming?.role]).filter(Boolean).map(r=>String(r).toUpperCase()).map(r=>r==='CUSTOMER'?'BUYER':r);
export function AuthProvider({children}){
 const [user,setUser]=useState(null),[loading,setLoading]=useState(true);
 const apply=data=>{
  if(data?.accessToken!==undefined)setAccessToken(data.accessToken);
  if(data?.refreshToken!==undefined)setRefreshToken(data.refreshToken);
  const incoming=data?.user;
  const normalized=incoming?{...incoming,roles:normalizeRoles(incoming)}:null;
  setUser(normalized);
  return normalized;
 };
 useEffect(()=>{let active=true;authApi.session().then(d=>{if(active)apply(d);}).catch(()=>{if(active)apply(null);}).finally(()=>{if(active)setLoading(false);});return()=>{active=false;};},[]);
 const login=async({portal,...data})=>{const response=await authApi.login(data);const incoming=response?.user;const roles=normalizeRoles(incoming);const admin=roles.some(r=>['ADMIN','SUPER_ADMIN'].includes(r));const allowed=data.adminPortal?admin:!admin&&(roles.includes('BUYER')||(portal==='seller'&&roles.includes('SELLER')));if(!incoming||!allowed)throw Error('This Account Cannot Access This Portal.');return apply(response);};
 const logout=()=>authApi.logout().then(()=>{apply(null);setAccessToken(null);setRefreshToken(null);}).catch(()=>{apply(null);setAccessToken(null);setRefreshToken(null);});
 return <AuthContext.Provider value={{user,loading,login,logout}}>{children}</AuthContext.Provider>;
}
