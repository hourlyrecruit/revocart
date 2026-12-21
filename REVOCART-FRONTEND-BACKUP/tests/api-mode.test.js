// @vitest-environment happy-dom
import {beforeAll,beforeEach,describe,it,expect,vi} from 'vitest';
import {webcrypto} from 'node:crypto';

let authApi, commerceApi, marketApi;
const BASE='http://localhost:5000/api/v1';

beforeAll(async () => {
  vi.stubEnv('VITE_API_BASE_URL', BASE);
  vi.stubGlobal('crypto', webcrypto);
  const commerce = await import('../src/services/commerceService.js');
  authApi = commerce.authApi;
  commerceApi = commerce.commerceApi;
  const market = await import('../src/services/marketplaceService.js');
  marketApi = market.marketApi;
});

function mockFetch(routes) {
  vi.stubGlobal('fetch', vi.fn(async (url, options = {}) => {
    const method = (options.method || 'GET').toUpperCase();
    const path = String(url).replace(BASE, '');
    const key = method + ' ' + path.split('?')[0];
    const handler = routes[key] || routes[path.split('?')[0]] || routes['*'];
    if (!handler) return new Response(JSON.stringify({message:'Not Found'}), {status:404});
    const result = await handler({url:path, options, method});
    if (result === null) return new Response(null, {status:204});
    return new Response(JSON.stringify(result), {status: result.__status || 200, headers:{'Content-Type':'application/json'}});
  }));
}

beforeEach(() => { localStorage.clear(); sessionStorage.clear(); });

describe('API mode auth and catalog', () => {
  it('logs in and loads catalog', async () => {
    mockFetch({
      'POST /auth/login': () => ({accessToken:'at', refreshToken:'rt', user:{userId:'u1', fullName:'Buyer', roles:['BUYER'], accountStatus:'ACTIVE'}}),
      'GET /products': () => ({content:[{id:'p1', name:'Phone', brand:'Acme', price:100, productType:'NEW', status:'ACTIVE'}], totalElements:1}),
      'GET /inventory/availability': () => ([{catalogProductId:'p1', purchasable:true, availableUnits:5}]),
    });
    const {user} = await authApi.login({email:'buyer@x.com', password:'pw'});
    expect(user.id).toBe('u1');
    const list = await commerceApi.catalog();
    expect(list[0].id).toBe('p1');
    expect(list[0].stock).toBe(5);
  });

  it('forwards catalog filters, reads product detail, and uses wishlist item endpoints', async () => {
    const urls=[];let rows=[{productId:'p1',name:'Phone'}];
    mockFetch({
      'POST /auth/login': () => ({accessToken:'at', refreshToken:'rt', user:{userId:'u1', fullName:'Buyer', roles:['BUYER'], accountStatus:'ACTIVE'}}),
      'GET /products': ({url}) => { urls.push(url); return {content:[{id:'p1',sku:'SKU1',name:'Phone',brand:'Acme',price:100,comparePrice:125,productType:'NEW',status:'ACTIVE',specs:'128 GB'}],totalElements:1}; },
      'GET /products/p1': () => ({id:'p1',sku:'SKU1',name:'Phone',brand:'Acme',price:100,comparePrice:125,productType:'NEW',status:'ACTIVE',specs:'128 GB'}),
      'GET /inventory/availability': ({url}) => { urls.push(url); return [{catalogProductId:'p1',purchasable:true,availableUnits:3}]; },
      'GET /wishlist': () => rows,
      'POST /wishlist/items': ({options}) => { urls.push('POST /wishlist/items '+options.body); rows=[{productId:'p1'}]; return {productId:'p1'}; },
      'DELETE /wishlist/items/p1': () => { urls.push('DELETE /wishlist/items/p1'); rows=[]; return null; },
    });
    const {user} = await authApi.login({email:'buyer@x.com', password:'pw'});
    const list = await commerceApi.catalog({query:'phone',category:'Mobiles',brand:'Acme',productType:'NEW',sort:'low',page:2,size:24});
    expect(list[0].originalPrice).toBe(125);
    expect(list[0].stock).toBe(3);
    expect(urls[0]).toContain('query=phone');
    expect(urls[0]).toContain('productType=NEW');
    expect(urls[0]).toContain('sort=priceAsc');
    expect(urls[0]).toContain('page=2');
    expect(urls[0]).toContain('size=24');
    expect(urls.find(u=>u.startsWith('/inventory/availability?'))).toContain('productIds=p1');
    const detail = await commerceApi.product('p1');
    expect(detail.id).toBe('p1');
    expect(detail.stock).toBe(3);
    expect(await marketApi.wishlist(user)).toEqual(['p1']);
    expect(await marketApi.toggleWishlist(user,'p1')).toEqual([]);
    expect(urls).toContain('DELETE /wishlist/items/p1');
    expect(await marketApi.toggleWishlist(user,'p1')).toEqual(['p1']);
    expect(urls.find(u=>u.startsWith('POST /wishlist/items '))).toContain('"productId":"p1"');
  });

  it('uses catalog admin endpoints for product list, save, archive, and restore', async () => {
    let posted;const putBodies=[];
    const baseProduct={id:'p1',sku:'SKU1',name:'Phone',brand:'Acme',category:'Mobiles',description:'Desc',productType:'NEW',price:100,comparePrice:125,currency:'INR',specs:'128 GB',status:'ACTIVE',featured:false};
    mockFetch({
      'POST /auth/login': () => ({accessToken:'at', refreshToken:'rt', user:{userId:'a1', fullName:'Admin', roles:['ADMIN'], accountStatus:'ACTIVE'}}),
      'GET /admin/products': () => ({content:[baseProduct,{...baseProduct,id:'p2',name:'Old',status:'INACTIVE'}],page:0,totalPages:1}),
      'GET /inventory/availability': () => [],
      'POST /admin/products': ({options}) => { posted=JSON.parse(options.body); return {...baseProduct,id:'p3',...posted}; },
      'GET /admin/products/p1': () => baseProduct,
      'PUT /admin/products/p1': ({options}) => { putBodies.push(JSON.parse(options.body)); return {...baseProduct,...putBodies.at(-1)}; },
      'GET /admin/products/p2': () => ({...baseProduct,id:'p2',status:'INACTIVE'}),
      'PUT /admin/products/p2': ({options}) => { const body=JSON.parse(options.body); putBodies.push(body); return {...baseProduct,id:'p2',status:body.status}; },
      'GET /admin/marketplace': () => ({stores:[],offers:[],repairs:[]}),
      'GET /admin/customers': () => ({content:[]}),
    });
    const {user} = await authApi.login({email:'admin@x.com', password:'pw'});
    const data = await marketApi.adminData(user,1);
    expect(data.catalog.map(p=>p.id)).toEqual(['p1']);
    expect(data.archivedProducts.map(p=>p.id)).toEqual(['p2']);
    const form={name:'Tablet',brand:'Revo',category:'Tablets',kind:'NEW',condition:'New',price:200,originalPrice:250,stock:5,spec:'64 GB',description:'Tablet',warranty:'One Year',imageUrl:''};
    const saved = await marketApi.saveProduct(user,form);
    expect(posted.productType).toBe('NEW');
    expect(posted.comparePrice).toBe(250);
    expect(posted.sku).toBeTruthy();
    expect(saved.originalPrice).toBe(250);
    await marketApi.deleteProduct(user,'p1');
    expect(putBodies[0].status).toBe('INACTIVE');
    await marketApi.restoreProduct(user,'p2');
    expect(putBodies.at(-1).status).toBe('ACTIVE');
  });
});

describe('API mode checkout and payment', () => {
  it('previews checkout and places an order', async () => {
    mockFetch({
      'POST /auth/login': () => ({accessToken:'at', refreshToken:'rt', user:{userId:'u1', fullName:'Buyer', roles:['BUYER'], accountStatus:'ACTIVE'}}),
      'GET /carts': () => ({items:[]}),
      'POST /carts/items': () => ({items:[{id:'ci1', productId:'p1', name:'Phone', brand:'Acme', imageUrl:null, productType:'NEW', unitPrice:100, quantity:1, lineTotal:100}]}),
      'GET /checkout/preview': () => ({items:[{id:'ci1', productId:'p1', name:'Phone', brand:'Acme', imageUrl:null, productType:'NEW', unitPrice:100, quantity:1, lineTotal:100}], subtotal:100, shippingFee:50, taxAmount:18, couponDiscountAmount:0, total:168, etaMaxDays:3}),
      'POST /checkout/orders': () => ({id:'o1', orderNumber:'RC-1', userId:'u1', status:'CONFIRMED', subtotal:100, shippingFee:50, total:168, currency:'INR', shippingAddress:{fullName:'B', phone:'9', line1:'L', city:'C', state:'S', pincode:'560001'}, items:[{id:'i1', productId:'p1', name:'Phone', imageUrl:null, productType:'NEW', unitPrice:100, quantity:1, lineTotal:100}], timeline:[], createdAt:new Date().toISOString()}),
      'POST /payments': () => ({id:'pay1', orderId:'o1', method:'UPI', status:'PENDING', gatewayOrderId:'gw1', razorpayKeyId:'rzp_test', amount:168}),
      'GET /orders/o1': () => ({id:'o1', orderNumber:'RC-1', userId:'u1', status:'CONFIRMED', subtotal:100, shippingFee:50, total:168, currency:'INR', shippingAddress:{fullName:'B', phone:'9', line1:'L', city:'C', state:'S', pincode:'560001'}, items:[{id:'i1', productId:'p1', name:'Phone', imageUrl:null, productType:'NEW', unitPrice:100, quantity:1, lineTotal:100}], timeline:[], createdAt:new Date().toISOString()}),
    });
    const {user} = await authApi.login({email:'buyer@x.com', password:'pw'});
    const q = await commerceApi.quote(user, [{id:'p1', qty:1}], 'standard', {name:'B', phone:'9', line:'L', city:'C', state:'S', pin:'560001'}, 'SAVE10');
    expect(q.total).toBe(168);
    expect(q.tax).toBe(18);
    const order = await commerceApi.place(user, q, 'UPI', 'req-1');
    expect(order.id).toBe('o1');
    expect(order.gatewayOrderId).toBe('gw1');
    expect(order.paymentId).toBe('pay1');
  });
});

describe('API mode orders and invoice', () => {
  it('loads shipments and invoice', async () => {
    mockFetch({
      'POST /auth/login': () => ({accessToken:'at', refreshToken:'rt', user:{userId:'u1', fullName:'Buyer', roles:['BUYER'], accountStatus:'ACTIVE'}}),
      'GET /orders': () => ({content:[{id:'o1', orderNumber:'RC-1', userId:'u1', status:'CONFIRMED', subtotal:100, shippingFee:50, total:168, currency:'INR', shippingAddress:{fullName:'B', phone:'9', line1:'L', city:'C', state:'S', pincode:'560001'}, items:[], timeline:[], createdAt:new Date().toISOString()}]}),
      'GET /payments': () => ({content:[]}),
      'GET /orders/o1/shipments': () => ([{id:'sh1', status:'DISPATCHED', courierProvider:'Manual', trackingNumber:'TRK1'}]),
      'GET /orders/o1/invoice': () => ({id:'inv1', invoiceNumber:'INV-1', status:'ISSUED'}),
    });
    const {user} = await authApi.login({email:'buyer@x.com', password:'pw'});
    const ships = await commerceApi.ownShipments(user, 'o1');
    expect(ships[0].id).toBe('sh1');
    const inv = await commerceApi.ownInvoice(user, 'o1');
    expect(inv.invoiceNumber).toBe('INV-1');
  });
});

describe('API mode admin fulfillment', () => {
  it('creates shipment and issues invoice', async () => {
    mockFetch({
      'POST /auth/login': () => ({accessToken:'at', refreshToken:'rt', user:{userId:'a1', fullName:'Admin', roles:['ADMIN'], accountStatus:'ACTIVE'}}),
      'POST /admin/orders/o1/shipments': () => ({id:'sh2', status:'PENDING'}),
      'POST /admin/orders/o1/invoice': () => ({id:'inv2', invoiceNumber:'INV-2', status:'ISSUED'}),
      'GET /admin/gst/reports/summary': () => ({total:100}),
    });
    const {user} = await authApi.login({email:'admin@x.com', password:'pw'});
    const sh = await commerceApi.createShipment(user, 'o1', {courierProvider:'Manual'});
    expect(sh.id).toBe('sh2');
    const inv = await commerceApi.issueInvoice(user, 'o1');
    expect(inv.invoiceNumber).toBe('INV-2');
    const gst = await commerceApi.gstReport(user);
    expect(gst.total).toBe(100);
  });
});
describe('API mode partial cancellation and returns', () => {
  it('sends partial cancellation with items and reason', async () => {
    let captured;
    mockFetch({
      'POST /auth/login': () => ({accessToken:'at', refreshToken:'rt', user:{userId:'u1', fullName:'Buyer', roles:['BUYER'], accountStatus:'ACTIVE'}}),
      'POST /orders/o1/cancel-items': ({options}) => { captured = JSON.parse(options.body); return {id:'o1', status:'PARTIALLY_CANCELLED'}; },
    });
    const {user} = await authApi.login({email:'buyer@x.com', password:'pw'});
    await commerceApi.ownCancelItems(user, 'o1', {items:[{orderItemId:'i1', quantity:1}], reason:'Damaged'});
    expect(captured.items).toEqual([{orderItemId:'i1', quantity:1}]);
    expect(captured.reason).toBe('Damaged');
  });

  it('sends return request with selected items and required fields', async () => {
    let captured;
    mockFetch({
      'POST /auth/login': () => ({accessToken:'at', refreshToken:'rt', user:{userId:'u1', fullName:'Buyer', roles:['BUYER'], accountStatus:'ACTIVE'}}),
      'POST /returns': ({options}) => { captured = JSON.parse(options.body); return {id:'r1', returnReference:'RC-RET-1', status:'REQUESTED'}; },
    });
    const {user} = await authApi.login({email:'buyer@x.com', password:'pw'});
    await commerceApi.createReturn(user, {
      orderId:'o1',
      returnMethod:'HOME_PICKUP',
      pickupAddress:'123 Main St',
      reason:'Defective',
      items:[{orderItemId:'i1', productId:'p1', categoryId:'c1', quantity:1}],
    });
    expect(captured.orderId).toBe('o1');
    expect(captured.returnMethod).toBe('HOME_PICKUP');
    expect(captured.pickupAddress).toBe('123 Main St');
    expect(captured.items[0]).toMatchObject({orderItemId:'i1', productId:'p1', categoryId:'c1', quantity:1});
  });

  it('lists returns', async () => {
    mockFetch({
      'POST /auth/login': () => ({accessToken:'at', refreshToken:'rt', user:{userId:'u1', fullName:'Buyer', roles:['BUYER'], accountStatus:'ACTIVE'}}),
      'GET /returns': () => ({content:[{id:'r1', returnReference:'RC-RET-1', orderId:'o1', status:'REQUESTED', returnMethod:'STORE_HANDOVER'}]}),
    });
    const {user} = await authApi.login({email:'buyer@x.com', password:'pw'});
    const r = await commerceApi.listReturns(user);
    expect((r.content || r)[0].id).toBe('r1');
  });
});
