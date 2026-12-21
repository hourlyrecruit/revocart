import React from 'react';
import GadgetArt from '../../../components/common/GadgetArt.jsx';
import {money} from '../../../constants/commerceData.js';
import './OrderItems.css';
export default function OrderItems({order}){return <div className="order-items">{order.items.map(i=><div key={i.orderItemId||i.id} className="order-item"><GadgetArt art={i.art} imageUrl={i.imageUrl}/><div><strong>{i.name}</strong><small>{i.condition} · Quantity {i.qty}</small></div><strong>{money(i.price*i.qty)}</strong></div>)}</div>}
