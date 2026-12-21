// Entry intent is determined by the requested route, never by a stored seller role.
export const sellerEntry=path=>path==='/seller'||path.startsWith('/seller/');
export const locationTarget=({pathname,search='',hash=''})=>pathname+search+hash;
export const signInPath=(staff=false,seller=false)=>staff?'/staff-access':seller?'/seller/login':'/login';

// Keep the return target local and customer-only. Seller and staff have their own fixed entry.
export function customerReturn(target){
 if(typeof target!=='string'||!target.startsWith('/')||target.startsWith('//')||target.includes('\\'))return '/';
 try{
  const url=new URL(target,'https://revocart.local');
  const path=decodeURIComponent(url.pathname);
  if(url.origin!=='https://revocart.local'||/^\/(admin|staff-access|seller|login|register|forgot-password|reports)(\/|$)/i.test(path))return '/';
  return url.pathname+url.search+url.hash;
 }catch{return '/';}
}
