# Main chat photo album metadata

This is a review-only PHP patch for the 72Virgin main-site chat backend. The Android build does not deploy it. The original /api?ajax_send=1 endpoint still receives one image at a time; legacy clients send no album metadata. An updated client additionally supplies album_id, album_index (zero-based) and album_total. A client groups only a complete, contiguous set from the same sender and thread, never by timestamps.

The patch was generated against 72Virgin_offline_chat_updated.php (SHA-256 bf819daa70a11d08e6ef50fb3ae8956375e502cf6ea01ea941e813608c510207). Compare the deployed source before applying anything. Test both initial HTML and message refresh on a staging deployment using two test accounts. Do not overwrite the server source with that historical baseline.

Until the backend carries this metadata through, newer receiving clients still render separate photos; the sending app can group its own confirmed files locally. Offline multiple selection is not enabled. Single-photo sends retain the existing behavior.
