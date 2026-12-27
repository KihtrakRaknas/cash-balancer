package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.users.domain.UserProfile;

import java.util.Optional;

/**
 * Account details for the signed-in user.
 *
 * @param profile stored account details
 * @param imageDownload temporary download for the current image, empty if none is set
 */
public record ProfileDetails(UserProfile profile, Optional<ImageDownload> imageDownload) {}
