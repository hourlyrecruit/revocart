import {describe,it,expect} from 'vitest';
import fs from 'node:fs';
import path from 'node:path';

const pages=[
 ['product','LandingPage','storefront'],
 ['product','ProductDetailsPage','product-detail-page'],
 ['reviews','ReviewsPage','reviews-page'],
 ['authentication','LoginPage','login-page'],
 ['authentication','RegisterPage','register-page'],
 ['authentication','ForgotPassword','forgot-password-page'],
 ['cart','CartPage','cart-page'],
 ['checkout','CheckoutPage','checkout-page'],
 ['payment','PaymentPage','payment-page'],
 ['orders','OrdersPage','orders-page'],
 ['delivery','DeliveryPage','delivery-page'],
 ['admin','AdminOrdersPage','admin-shell'],
 ['admin','AdminProductsPage','admin-products-page'],
 ['admin','AdminDiscountsPage','admin-discounts-page']
];
describe('Page stylesheet organization',()=>{
 it('each implemented page directly imports its matching scoped CSS stylesheet',()=>{
  for(const [module,name,scope] of pages){
   const base=path.join(process.cwd(),'src','modules',module,'pages',name);
   const jsx=fs.readFileSync(base+'.jsx','utf8');
   const css=fs.readFileSync(base+'.css','utf8');
   expect(jsx).toContain("import './"+name+".css'");
   expect(jsx).toContain(scope);
   expect(css).toContain('.'+scope);
  }
 });
 it('header and footer own their styles; old monolithic stylesheets are not present',()=>{
  for(const [folder,name] of [['header','Header'],['footer','Footer']]){
   const base=path.join(process.cwd(),'src','components',folder,name);
   expect(fs.readFileSync(base+'.jsx','utf8')).toContain("import './"+name+".css'");
   expect(fs.existsSync(base+'.css')).toBe(true);
  }
  expect(fs.existsSync('src/styles/global.css')).toBe(false);
  expect(fs.existsSync('src/styles/revocart.css')).toBe(false);
  const main=fs.readFileSync('src/main.jsx','utf8');
  expect(main).not.toContain('global.css');
  expect(main).not.toContain('revocart.css');
 });
});
