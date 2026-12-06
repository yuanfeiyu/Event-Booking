package com.campus.activities.registration;

import java.util.Optional;

public interface RegistrationLookup {

    Optional<Long> findId(long activityId, String mobile);
}
