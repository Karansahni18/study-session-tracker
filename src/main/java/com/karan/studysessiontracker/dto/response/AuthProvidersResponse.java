package com.karan.studysessiontracker.dto.response;

/** Which sign-in methods the server has been configured for, so the UI only shows working buttons. */
public record AuthProvidersResponse(boolean google, boolean github, boolean emailDelivery, boolean phone) {
}
