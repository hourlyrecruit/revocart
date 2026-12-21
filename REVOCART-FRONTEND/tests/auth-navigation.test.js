import {it,expect} from 'vitest';
import {customerReturn,sellerEntry,signInPath} from '../src/utils/authNavigation.js';
it('chooses login routes based on intended portal, not seller account history',()=>{
 expect(signInPath(false,sellerEntry('/seller'))).toBe('/seller/login');
 expect(signInPath(false,sellerEntry('/cart'))).toBe('/login');
 expect(signInPath(false,sellerEntry('/checkout'))).toBe('/login');
 expect(signInPath(true)).toBe('/staff-access');
});
it('keeps safe customer continuation routes and rejects seller, staff and external targets',()=>{
 expect(customerReturn('/cart')).toBe('/cart');
 expect(customerReturn('/products?q=mobile#listings')).toBe('/products?q=mobile#listings');
 for(const path of ['/seller','/seller/login','/admin/orders','/staff-access','/reports','//example.test','/\\example.test','/products/../seller','/%73eller'])expect(customerReturn(path)).toBe('/');
});
