import React from 'react';
import {Routes,Route} from 'react-router-dom';
import LandingPage from '../modules/product/pages/LandingPage.jsx';
import LoginPage from '../modules/authentication/pages/LoginPage.jsx';
import RegisterPage from '../modules/authentication/pages/RegisterPage.jsx';
import ForgotPassword from '../modules/authentication/pages/ForgotPassword.jsx';
import ProtectedRoute from '../modules/authentication/components/ProtectedRoute.jsx';
import CartPage from '../modules/cart/pages/CartPage.jsx';
import CheckoutPage from '../modules/checkout/pages/CheckoutPage.jsx';
import PaymentPage from '../modules/payment/pages/PaymentPage.jsx';
import OrdersPage from '../modules/orders/pages/OrdersPage.jsx';
import ReturnsPage from '../modules/returns/pages/ReturnsPage.jsx';
import SupportTicketsPage from '../modules/support/pages/SupportTicketsPage.jsx';
import WarrantyClaimsPage from '../modules/warranty/pages/WarrantyClaimsPage.jsx';
import NotificationPreferencesPage from '../modules/notifications/pages/NotificationPreferencesPage.jsx';
import DeliveryPage from '../modules/delivery/pages/DeliveryPage.jsx';
import AdminOrdersPage from '../modules/admin/pages/AdminOrdersPage.jsx';
import AdminFulfillmentPage from '../modules/admin/pages/AdminFulfillmentPage.jsx';
import AdminPricingPage from '../modules/admin/pages/AdminPricingPage.jsx';
import ModulePlaceholder from '../components/common/ModulePlaceholder.jsx';
import CatalogPage from '../modules/product/pages/CatalogPage.jsx';
import ProfilePage from '../modules/customer/pages/ProfilePage.jsx';
import KycPage from '../modules/kyc/pages/KycPage.jsx';
import SellerPage from '../modules/seller/pages/SellerPage.jsx';
import RepairPage from '../modules/repair/pages/RepairPage.jsx';
import StoresPage from '../modules/stores/pages/StoresPage.jsx';
import PricePage from '../modules/price/pages/PricePage.jsx';
import OffersPage from '../modules/offers/pages/OffersPage.jsx';
import WishlistPage from '../modules/wishlist/pages/WishlistPage.jsx';
import AdminProductsPage from '../modules/admin/pages/AdminProductsPage.jsx';
import AdminInventoryPage from '../modules/admin/pages/AdminInventoryPage.jsx';
import AdminDiscountsPage from '../modules/admin/pages/AdminDiscountsPage.jsx';
import AdminMarketplacePage from '../modules/admin/pages/AdminMarketplacePage.jsx';
import ReportsPage from '../modules/reports/pages/ReportsPage.jsx';
import ProductDetailsPage from '../modules/product/pages/ProductDetailsPage.jsx';
import ReviewsPage from '../modules/reviews/pages/ReviewsPage.jsx';
import PortalSessionGuard from './PortalSessionGuard.jsx';
export function AppRoutes(){return <PortalSessionGuard><Routes>
 <Route path="/" element={<LandingPage/>}/><Route path="/login" element={<LoginPage key="customer-login"/>}/><Route path="/register" element={<RegisterPage key="customer-register"/>}/><Route path="/forgot-password" element={<ForgotPassword key="customer-forgot"/>}/><Route path="/seller/login" element={<LoginPage key="seller-login" seller/>}/><Route path="/seller/register" element={<RegisterPage key="seller-register" seller/>}/><Route path="/seller/forgot-password" element={<ForgotPassword key="seller-forgot" seller/>}/><Route path="/staff-access" element={<LoginPage key="staff-login" staff/>}/><Route path="/staff-access/forgot" element={<ForgotPassword staff/>}/>
 <Route path="/cart" element={<CartPage/>}/><Route path="/buy" element={<CatalogPage/>}/><Route path="/products" element={<CatalogPage/>}/><Route path="/products/:id" element={<ProductDetailsPage/>}/><Route path="/reviews" element={<ReviewsPage/>}/><Route path="/categories" element={<CatalogPage/>}/><Route path="/search" element={<CatalogPage/>}/><Route path="/wishlist" element={<WishlistPage/>}/><Route path="/repair" element={<RepairPage/>}/><Route path="/stores" element={<StoresPage/>}/><Route path="/price" element={<PricePage/>}/><Route path="/offers" element={<OffersPage/>}/>
 <Route element={<ProtectedRoute roles={['BUYER']}/>}>
 <Route path="/customer" element={<ProfilePage/>}/><Route path="/checkout" element={<CheckoutPage/>}/><Route path="/payment" element={<PaymentPage/>}/><Route path="/orders" element={<OrdersPage/>}/><Route path="/orders/:id" element={<OrdersPage/>}/><Route path="/returns" element={<ReturnsPage/>}/><Route path="/support" element={<SupportTicketsPage/>}/><Route path="/warranty" element={<WarrantyClaimsPage/>}/><Route path="/notifications/preferences" element={<NotificationPreferencesPage/>}/><Route path="/delivery" element={<DeliveryPage/>}/><Route path="/delivery/:id" element={<DeliveryPage/>}/>
 </Route>
 <Route element={<ProtectedRoute roles={['BUYER','SELLER']}/>}><Route path="/seller" element={<SellerPage/>}/><Route path="/kyc" element={<KycPage/>}/></Route>
 <Route element={<ProtectedRoute roles={['ADMIN','SUPER_ADMIN']}/>}>
 <Route path="/admin/marketplace" element={<AdminMarketplacePage/>}/><Route path="/admin/products" element={<AdminProductsPage/>}/><Route path="/admin/inventory" element={<AdminInventoryPage/>}/><Route path="/admin/discounts" element={<AdminDiscountsPage/>}/><Route path="/reports" element={<ReportsPage/>}/><Route path="/admin" element={<AdminOrdersPage/>}/><Route path="/admin/orders" element={<AdminOrdersPage/>}/><Route path="/admin/fulfillment" element={<AdminFulfillmentPage/>}/><Route path="/admin/pricing" element={<AdminPricingPage/>}/>
 </Route>
 {[['/notifications','Notifications','P1']].map(([path,title,phase])=><Route key={path} path={path} element={<ModulePlaceholder title={title} phase={phase}/>}/>)}
 <Route path="*" element={<ModulePlaceholder title="Page Not Found" phase="Navigation"/>}/>
 </Routes></PortalSessionGuard>}
