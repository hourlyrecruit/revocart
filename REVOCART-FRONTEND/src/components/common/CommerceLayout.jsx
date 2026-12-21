import './UIPrimitives.css';
import './CommerceLayout.css';
import React from 'react';
import {Link} from 'react-router-dom';
import Header from '../header/Header.jsx';
import Footer from '../footer/Footer.jsx';
import {money,labelStatus} from '../../constants/commerceData.js';
export function Status({value}){return <span className={'status-chip status-'+String(value).toLowerCase()}>{labelStatus(value)}</span>}
export function Alert({error,message}){return error?<p role="alert" className="alert error">{error}</p>:message?<p role="status" className="alert success">{message}</p>:null;}
export function Empty({title,detail,to='/',cta='Explore Gadgets'}){return <div className="empty-state"><h2>{title}</h2><p>{detail}</p><Link className="primary-button" to={to}>{cta}</Link></div>}
export function PriceSummary({subtotal,shipping,tax,discount,total,title='Price Details',children}){return <aside className="panel price-summary"><h2>{title}</h2><div><span>Subtotal</span><strong>{money(subtotal)}</strong></div>{shipping!==undefined&&<div><span>Delivery</span><strong>{money(shipping)}</strong></div>}{tax!==undefined&&<div><span>Tax</span><strong>{money(tax)}</strong></div>}{discount>0&&<div><span>Coupon Discount</span><strong>−{money(discount)}</strong></div>}<div className="total-row"><span>{shipping===undefined?'Cart Total':'Total Payable'}</span><strong>{money(total)}</strong></div>{children}</aside>}
export default function CommerceLayout({title,subtitle,step,children,pageClass=""}){return <><Header/><main className={"container commerce-main "+pageClass}>{step&&<nav className="steps">{[['Cart','/cart'],['Checkout','/checkout'],['Payment','/payment']].map(([name,to],i)=><Link key={name} className={step===i+1?'active':step>i+1?'completed':''} to={to}><span>{i+1}</span>{name}</Link>)}</nav>}<div className="page-heading"><div><h1>{title}</h1>{subtitle&&<p>{subtitle}</p>}</div></div>{children}</main><Footer/></>}
