-- ============================================================================
-- RevoCart Local PostgreSQL Database Provisioning
-- Database-per-service isolation: 10 independent module databases
-- ============================================================================

-- revocart_identity is created by POSTGRES_DB when the container starts.
-- Create it only if POSTGRES_DB was set to another database name.
SELECT 'CREATE DATABASE revocart_identity'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'revocart_identity')\gexec
CREATE DATABASE revocart_partner_procurement;
CREATE DATABASE revocart_catalog_search;
CREATE DATABASE revocart_inventory_refurb;
CREATE DATABASE revocart_pricing_checkout;
CREATE DATABASE revocart_order_fulfillment;
CREATE DATABASE revocart_payments;
CREATE DATABASE revocart_operations;
CREATE DATABASE revocart_support_notification;
CREATE DATABASE revocart_reporting;
