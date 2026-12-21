import React,{useState,useEffect} from 'react';
import {Link} from 'react-router-dom';
import CommerceLayout,{Alert,Empty} from '../../../components/common/CommerceLayout.jsx';
import {marketApi} from '../../../services/marketplaceService.js';
import {ReviewCard,RatingStars,averageRating} from '../components/ProductReviews.jsx';
import './ReviewsPage.css';
export default function ReviewsPage(){const [rows,setRows]=useState([]),[loading,setLoading]=useState(true);useEffect(()=>{marketApi.allReviews().then(r=>setRows(Array.isArray(r)?r:r.content||[])).catch(()=>setRows([])).finally(()=>setLoading(false));},[]);return <CommerceLayout pageClass="reviews-page" title="Customer Reviews" subtitle="Explore Verified Purchase Feedback From RevoCart Customers.">{loading?<p>Loading Reviews...</p>:rows.length?<section className="panel"><div className="reviews-overview"><strong>{averageRating(rows).toFixed(1)} / 5</strong><RatingStars rating={averageRating(rows)}/><span>{rows.length} Published Reviews</span></div>{rows.map(r=><ReviewCard key={r.id} review={r} showProduct/>)}</section>:<Empty title="No Published Reviews Yet" detail="Customers Can Submit Reviews After Delivery." to="/products" cta="Explore Gadgets"/>}<Link className="text-link" to="/orders">Review Your Delivered Purchases →</Link></CommerceLayout>}
