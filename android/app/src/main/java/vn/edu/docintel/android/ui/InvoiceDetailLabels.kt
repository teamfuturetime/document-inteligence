package vn.edu.docintel.android.ui

import vn.edu.docintel.android.R

internal val invoiceSellerLabels = linkedMapOf(
    "invoice_number" to R.string.invoice_invoice_number,
    "invoice_date" to R.string.invoice_invoice_date,
    "invoice_time" to R.string.invoice_invoice_time,
    "seller_name" to R.string.invoice_seller_name,
    "seller_address" to R.string.invoice_seller_address,
    "seller_tax_id" to R.string.invoice_seller_tax_id,
    "seller_phone" to R.string.invoice_seller_phone,
)

internal val invoiceBuyerLabels = linkedMapOf(
    "buyer_name" to R.string.invoice_buyer_name,
    "buyer_address" to R.string.invoice_buyer_address,
    "buyer_tax_id" to R.string.invoice_buyer_tax_id,
)

internal val invoiceTotalsLabels = linkedMapOf(
    "subtotal" to R.string.invoice_subtotal,
    "discount_amount" to R.string.invoice_discount_amount,
    "tax_rate" to R.string.invoice_tax_rate,
    "tax_amount" to R.string.invoice_tax_amount,
    "tax_included" to R.string.invoice_tax_included,
    "service_fee" to R.string.invoice_service_fee,
    "total_amount" to R.string.invoice_total_amount,
    "currency" to R.string.invoice_currency,
    "payment_method" to R.string.invoice_payment_method,
    "cash_received" to R.string.invoice_cash_received,
    "change_amount" to R.string.invoice_change_amount,
)

internal val invoiceRowLabels = linkedMapOf(
    "product_code" to R.string.invoice_row_product_code,
    "product_name" to R.string.invoice_row_product_name,
    "unit" to R.string.invoice_row_unit,
    "quantity" to R.string.invoice_row_quantity,
    "unit_price" to R.string.invoice_row_unit_price,
    "discount_amount" to R.string.invoice_row_discount_amount,
    "line_amount" to R.string.invoice_row_line_amount,
)
