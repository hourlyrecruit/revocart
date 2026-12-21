import '../common/UIPrimitives.css';
import './Header.css';
import React,{useEffect,useState} from 'react';
import {Link,NavLink,useLocation,useNavigate} from 'react-router-dom';
import {Search,Heart,ShoppingCart,User,Bell,PlusCircle,Menu,ChevronDown,LogOut,Package,LockKeyhole,Home,ShoppingBag,Tag,Wrench,RefreshCw,Store} from 'lucide-react';
import BrandLogo from '../common/BrandLogo.jsx';
import {useCart} from '../../hooks/useCart.js';
import {useAuth} from '../../hooks/useAuth.js';
import {CATEGORIES,loadCategories} from '../../services/marketplaceService.js';

export default function Header(){
 const {totalCount}=useCart(),{user,logout}=useAuth(),nav=useNavigate(),location=useLocation();
 const searchQuery=new URLSearchParams(location.search).get('q')||'';
 const [query,setQuery]=useState(searchQuery),[categories,setCategories]=useState(CATEGORIES);
 useEffect(()=>setQuery(searchQuery),[searchQuery]);
 useEffect(()=>{loadCategories().then(setCategories).catch(()=>{});},[]);
 const admin=user?.roles?.some(r=>['ADMIN','SUPER_ADMIN'].includes(r));
 const selectedCategory=new URLSearchParams(location.search).get('category');
 const selectCategory=e=>{
  const value=e.target.value;
  if(value==='__all')nav('/categories');
  else if(value)nav('/products?category='+encodeURIComponent(value));
  else nav('/products');
 };
 return <header className="site-header"><div className="header-top container"><BrandLogo/>
 <form className="searchbar" role="search" aria-label="Find Gadgets" onSubmit={e=>{e.preventDefault();nav('/products?q='+encodeURIComponent(query.trim()));}}>
  <input type="search" aria-label="Search Gadgets" placeholder="Search For Mobiles, Laptops, Cameras..." value={query} onChange={e=>setQuery(e.target.value)}/>
  <button type="submit" aria-label="Search"><Search size={22}/></button>
 </form>
 <nav className="utility-nav" aria-label="Account And Shopping">
 <Link to="/wishlist"><Heart size={22}/><small>Wishlist</small></Link>
 <Link to="/notifications"><Bell size={22}/><small>Notifications</small></Link>
 <Link to="/cart" className="cart-link"><ShoppingCart size={23}/>{totalCount>0&&<b>{totalCount}</b>}<small>Cart</small></Link>
 {user?<>{!admin&&<Link to="/customer"><User size={22}/><small>Profile</small></Link>}<Link to={admin?'/admin':'/orders'}><Package size={22}/><small>{admin?'Orders':'My Orders'}</small></Link><button className="icon-action" onClick={async()=>{await logout();nav('/');}} aria-label="Sign Out"><LogOut size={20}/><small>Sign Out</small></button></>:<div className="guest-account-actions"><Link className="outline-button" to="/login"><User size={17}/> Sign In</Link></div>}
 <Link className="green-button sell-top" to="/seller"><PlusCircle size={18}/> Sell Now</Link>
 <Link className="staff-entry" to="/staff-access" aria-label="Staff Access" title="Staff Access"><LockKeyhole size={16}/></Link>
 </nav></div>
 <nav className="category-nav container market-navigation" aria-label="Main Navigation">
 <NavLink end to="/"><Home size={20}/>Home</NavLink>
 <div className="header-category-select">
  <Menu size={18} aria-hidden="true"/>
  <select aria-label="Select By Category" value={categories.includes(selectedCategory)?selectedCategory:''} onChange={selectCategory}>
   <option value="">All Categories</option><option value="__all">View All Categories</option>
   {categories.map(category=><option key={category} value={category}>{category}</option>)}
  </select>
  <ChevronDown size={15} aria-hidden="true"/>
 </div>
 <NavLink to="/products"><ShoppingBag size={20}/>Buy Gadgets</NavLink>
 <NavLink to="/seller"><PlusCircle size={20}/>Sell Gadget</NavLink>
 <NavLink to="/seller"><RefreshCw size={20}/>Exchange</NavLink>
 <NavLink to="/offers"><Tag size={20}/>Offers</NavLink>
 <NavLink to="/repair"><Wrench size={20}/>Repair Services</NavLink>
 </nav></header>;
}
