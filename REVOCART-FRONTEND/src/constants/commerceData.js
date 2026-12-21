export const ORDER_STEPS=['CONFIRMED','PROCESSING','PACKED','SHIPPED','OUT_FOR_DELIVERY','DELIVERED'];
export const labelStatus=(s='')=>String(s).toLowerCase().replaceAll('_',' ').replace(/\b\w/g,c=>c.toUpperCase());
export const money=n=>'₹'+Number(n||0).toLocaleString('en-IN',{maximumFractionDigits:2});
export const dateText=d=>d?new Date(d).toLocaleDateString('en-IN',{day:'numeric',month:'short',year:'numeric'}):'Pending';
