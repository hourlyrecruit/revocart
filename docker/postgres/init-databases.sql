-- ============================================================================
-- RevoCart Local PostgreSQL Database Provisioning
-- Database-per-service isolation: 10 independent module databases
-- ============================================================================

CREATE DATABASE revocart_identity;
CREATE DATABASE revocart_partner_procurement;
CREATE DATABASE revocart_catalog_search;
CREATE DATABASE revocart_inventory_refurb;
CREATE DATABASE revocart_pricing_checkout;
CREATE DATABASE revocart_order_fulfillment;
CREATE DATABASE revocart_payments;
CREATE DATABASE revocart_operations;
CREATE DATABASE revocart_support_notification;
CREATE DATABASE revocart_reporting;
