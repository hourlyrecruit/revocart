import '../../../components/common/UIPrimitives.css';
import React from 'react';
import {Navigate,Outlet,useLocation,Link} from 'react-router-dom';
import {sellerEntry,signInPath,locationTarget} from '../../../utils/authNavigation.js';
import {useAuth} from '../../../hooks/useAuth.js';
export default function ProtectedRoute({roles}){const {user,loading}=useAuth(),location=useLocation();const staff=roles.includes('ADMIN');if(loading)return <div className="empty-state">Loading Session...</div>;if(!user)return <Navigate to={signInPath(staff,sellerEntry(location.pathname))} state={{from:locationTarget(location)}} replace/>;if(user.accountStatus!=='ACTIVE'||!user.roles?.some(r=>roles.includes(r)))return <div className="empty-state"><h1>Access Restricted</h1><p>Your Account Does Not Have Permission To Open This Page.</p><Link className="primary-button" to="/">Back To Store</Link></div>;return <Outlet/>}
