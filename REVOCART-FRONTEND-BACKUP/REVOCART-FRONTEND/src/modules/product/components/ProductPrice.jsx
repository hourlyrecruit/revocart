import React from 'react';
import {money} from '../../../constants/commerceData.js';
import './ProductPrice.css';

// Displays backend price values only:
// - selling price (price)
// - original price (comparePrice / originalPrice) only when it is a valid, higher value
// - discount percentage/amount only when supplied by the backend (no frontend derivation)
export default function ProductPrice({product, className = ''}) {
 const selling = Number(product?.price);
 const original = Number(product?.originalPrice ?? product?.comparePrice);
 const validOriginal = Number.isFinite(selling) && selling >= 0 && Number.isFinite(original) && original > selling;
 const providedPercent = Number(product?.discountPercent ?? product?.discountPercentage);
 const providedAmount = Number(product?.discountAmount ?? product?.discount);
 const showPercent = Number.isFinite(providedPercent) && providedPercent > 0;
 const showAmount = !showPercent && Number.isFinite(providedAmount) && providedAmount > 0;
 return <div className={'product-price-block ' + className}>
  <strong>{money(Number.isFinite(selling) ? selling : 0)}</strong>
  {validOriginal && <del aria-label={'Original Price ' + money(original)}>{money(original)}</del>}
  {showPercent && <span>{Math.round(providedPercent)}% Off</span>}
  {showAmount && <span>{money(providedAmount)} Off</span>}
 </div>;
}