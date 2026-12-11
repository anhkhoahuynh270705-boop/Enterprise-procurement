package com.example.shopping.requestForQuotation.service;

/**
 * Sends accept / reject notification emails to suppliers after an RFQ's
 * winning supplier(s) have been approved by the checker.
 */
public interface RfqSelectionEmailService {

    /** Notifies a supplier that they were selected for the RFQ. */
    void sendSelectionAccepted(String recipientEmail, String supplierName, String rfqCode, String rfqTitle);

    /** Notifies a supplier that they were not selected for the RFQ. */
    void sendSelectionRejected(String recipientEmail, String supplierName, String rfqCode, String rfqTitle);
}
