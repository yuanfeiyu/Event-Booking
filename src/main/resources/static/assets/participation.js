// Keep the original form and typed values available if the request never reaches the server.
document.addEventListener("submit", async event => {
    const form = event.target;
    if (!form.matches(".participation-form")) return;
    event.preventDefault();
    const submit = form.querySelector("button[type=submit]");
    if (submit.disabled) return;
    const notice = form.querySelector("[data-network-error]");
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 15000);
    submit.disabled = true;
    notice.hidden = true;
    try {
        const response = await fetch(form.action, {
            method: "POST", signal: controller.signal, body: new URLSearchParams(new FormData(form)), redirect: "error"
        });
        if (response.status === 403) {
            notice.textContent = "页面已过期，请刷新页面后重试。";
            notice.hidden = false;
            return;
        }
        if (!response.ok && response.status !== 404) throw new Error();
        const result = new DOMParser().parseFromString(await response.text(), "text/html");
        const main = result.querySelector("main");
        if (!main) throw new Error();
        document.title = result.title;
        document.querySelector("main").replaceWith(main);
        main.tabIndex = -1;
        main.focus({preventScroll: true});
        window.scrollTo(0, 0);
    } catch {
        notice.textContent = "未能确认提交结果，请检查网络后重试。重复提交不会新增记录。";
        notice.hidden = false;
    } finally {
        clearTimeout(timeout);
        submit.disabled = false;
    }
});
