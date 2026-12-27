package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;

/**
 * Values used to write a complete Firestore user document.
 *
 * @param profile account details
 * @param identity linked authentication issuer and subject
 */
record UserDocument(UserProfile profile, ExternalIdentity identity) {}
