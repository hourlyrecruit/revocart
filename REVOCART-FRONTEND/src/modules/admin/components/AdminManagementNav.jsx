import React from 'react';
import {Link,NavLink} from 'react-router-dom';
import {Package,Tag,ShoppingCart,ShieldCheck,ChartNoAxesCombined,Plus,Truck,IndianRupee,Warehouse} from 'lucide-react';
import './AdminManagementNav.css';
export default function AdminManagementNav({quickActions=false}){
 return <section className="admin-management-nav" aria-label="Admin Management">
 <nav className="admin-management-menu" aria-label="Admin Navigation">
 {[[ShoppingCart,'Orders','/admin/orders'],[Truck,'Fulfillment','/admin/fulfillment'],[IndianRupee,'Pricing & GST','/admin/pricing'],[Package,'Products','/admin/products'],[Warehouse,'Inventory','/admin/inventory'],[Tag,'Discounts & Offers','/admin/discounts'],[ShieldCheck,'Marketplace','/admin/marketplace'],[ChartNoAxesCombined,'Reports','/reports']].map(([Icon,label,to])=><NavLink key={to} to={to} end className={({isActive})=>isActive?'active':''}><Icon size={19}/>{label}</NavLink>)}
 </nav>
 {quickActions&&<div className="admin-quick-grid"><div className="admin-quick-card product-quick"><div className="admin-quick-icon"><Package size={28}/></div><div className="admin-quick-content"><h2>Product Management</h2><p>Add, View, Edit And Delete Products</p><div className="actions"><Link className="green-button" to="/admin/products?mode=add"><Plus size={17}/> Add Product</Link><Link className="outline-button" to="/admin/products">Manage Products</Link></div></div></div><div className="admin-quick-card offer-quick"><div className="admin-quick-icon"><Tag size={28}/></div><div className="admin-quick-content"><h2>Discount & Offer Management</h2><p>Create Coupons, Manage Promotions And Hero Banners</p><div className="actions"><Link className="green-button" to="/admin/discounts?mode=add"><Plus size={17}/> Add Discount</Link><Link className="outline-button" to="/admin/discounts">Manage Discounts</Link></div></div></div></div>}
 </section>;
}
