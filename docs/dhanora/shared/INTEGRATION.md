# Two-client acceptance test

Use a fresh synthetic shop and a disposable HTTPS deployment you control. Keep the session token out of screenshots, recordings and source files. A phone cannot connect to the laptop's 127.0.0.1 address. The web repository's loopback demo is for a single browser. For connected Android, use its configurable setup and a trusted HTTPS origin.

1. Open the same shop in the browser and in Android **Settings → Connection**. Start with ₹50,000 remaining. Confirm the shop name and business week match. Offline sample history stays separate.
2. Upload the grocery photo using the phone. In the browser, refresh and locate the same ₹18,500 paid bill. Compare the invoice ID, purchase order PO-101 and receipt. The remaining budget should be ₹31,500.
3. Upload the grocery PDF in the browser. This is the same supplier and invoice in another format. Check that the new record is blocked, with no new receipt. Refresh Android to confirm the remaining balance.
4. Use Android to submit the changed-payee sample. Verify the destination ending in 9999 differs from the saved 4104. Review **Agent checks**. The order and budget checks after the failed destination check should be skipped. Reject the bill in the browser with a synthetic note. Refresh and reopen it on Android. Confirm rejection and the audit entry.
5. Open **Simulation** and run the week on one client. Check the results on that client. No synthetic simulation invoice should appear in the shared shop or change the budget.
6. Review **Operations → Cash plan** on both clients. For a new isolated rehearsal, follow the [payment safety examples](https://github.com/VedantKawade3/Dhanora/blob/main/docs/payment-safety.md).

When investigating a timeout, reload the invoice and payment log before retrying. A pending reservation must never be counted as a second payment. Use the stored draft's retry path to preserve its request key.
