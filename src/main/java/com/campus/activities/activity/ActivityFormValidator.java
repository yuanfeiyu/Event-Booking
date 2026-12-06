package com.campus.activities.activity;

import java.util.List;

import org.springframework.validation.BindingResult;

final class ActivityFormValidator {

    private ActivityFormValidator() {}

    static ActivityMaterials validateAndReadMaterials(
            ActivityForm form, List<ActivityRepository.ActivityType> types, BindingResult errors) {
        validateSchedule(form.schedule(), errors);
        validateType(form.typeId(), types, errors);
        return ActivityMaterialForm.read(form, errors);
    }

    private static void validateSchedule(ActivitySchedule schedule, BindingResult errors) {
        for (var violation : schedule.violations()) {
            String field = switch (violation.part()) {
                case START -> "startsAt";
                case END -> "endsAt";
                case DEADLINE -> "registrationDeadline";
            };
            switch (violation.problem()) {
                case OUT_OF_RANGE -> errors.rejectValue(field, "unsupportedTime", "请选择 1000 至 9999 年之间的时间");
                case PRECISION -> errors.rejectValue(field, "unsupportedPrecision", "时间最多支持 6 位小数秒");
                case END_BEFORE_OR_AT_START -> errors.rejectValue(field, "invalidOrder", "结束时间必须晚于开始时间");
                case DEADLINE_AFTER_START -> errors.rejectValue(field, "invalidDeadline", "报名截止时间不得晚于活动开始时间");
            }
        }
    }

    static void validateType(Long typeId, List<ActivityRepository.ActivityType> types, BindingResult errors) {
        if (typeId != null && types.stream().noneMatch(type -> type.id() == typeId)) {
            errors.rejectValue("typeId", "unknownType", "请选择有效的活动类型");
        }
    }
}
