import {money} from './commerceData.js';
export const activeOffer=(o,now=Date.now())=>o.status==='ACTIVE'&&(!o.startsAt||Date.parse(o.startsAt+'T00:00:00')<=now)&&(!o.endsAt||Date.parse(o.endsAt+'T23:59:59.999')>=now);
export const couponLabel=o=>o.mode==='PERCENT'?Number(o.amount)+'% Off':money(o.amount)+' Off';
export const salePercent=p=>Number(p.originalPrice)>Number(p.price)&&Number(p.price)>0?Math.round((1-p.price/p.originalPrice)*100):0;
export const couponDiscount=(o,subtotal)=>Math.min(subtotal,Math.max(0,Math.round((o.mode==='PERCENT'?subtotal*Number(o.amount)/100:Number(o.amount))*100)/100),o.cap>0?Number(o.cap):Infinity);
