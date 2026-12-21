export function formatCurrency(amount) {
  const symbol = import.meta.env.VITE_CURRENCY_SYMBOL || '₹';
  return `${symbol}${Number(amount).toLocaleString('en-IN')}`;
}
