const editor = document.getElementById("activity-editor");
const fields = editor.elements;
const view = document.getElementById("cover-view");
const clear = document.getElementById("clear-cover");
let objectUrl;
let dirty = editor.dataset.unsaved === "true";

function renderCover() {
    if (objectUrl) URL.revokeObjectURL(objectUrl);
    const file = fields.cover.files[0];
    objectUrl = file && !fields.cover.validationMessage ? URL.createObjectURL(file) : null;
    clear.hidden = !file;
    const saved = fields.removeCover?.checked ? "" : view.dataset.saved;
    view.src = objectUrl || saved || view.dataset.default + (fields.typeId.value || "4") + ".svg";
}
function validateSchedule() {
    const {registrationDeadline: deadline, startsAt: start, endsAt: end} = fields;
    if (start.type === "hidden") return;
    for (const [input, message] of [
        [deadline, deadline.value && start.value && deadline.value > start.value ? "报名截止不能晚于活动开始" : ""],
        [end, end.value && start.value && end.value <= start.value ? "结束时间必须晚于开始时间" : ""]
    ]) {
        input.setCustomValidity(message);
        let hint = input.parentElement.querySelector(".time-warning");
        if (!hint) {
            hint = document.createElement("small");
            hint.className = "field-error time-warning";
            input.after(hint);
        }
        hint.textContent = message;
    }
}
editor.addEventListener("input", () => { dirty = true; validateSchedule(); });
editor.addEventListener("change", ({target}) => {
    if (target.type === "file") {
        const file = target.files[0];
        target.setCustomValidity(file?.size > 5242880 ? "单个文件不能超过 5 MB" : "");
        if (file && target === fields.cover && fields.removeCover) fields.removeCover.checked = false;
        if (file && target === fields.attachment && fields.removeAttachment) fields.removeAttachment.checked = false;
        if (!target.checkValidity()) target.reportValidity();
    }
    if (target === fields.removeCover && target.checked) {
        fields.cover.value = "";
        fields.cover.setCustomValidity("");
    }
    renderCover();
});
clear.addEventListener("click", () => {
    fields.cover.value = "";
    fields.cover.setCustomValidity("");
    renderCover();
});
editor.addEventListener("submit", event => {
    if (event.submitter?.id !== "preview") dirty = false;
});
window.addEventListener("beforeunload", event => {
    if (dirty) { event.preventDefault(); event.returnValue = true; }
});
renderCover();
