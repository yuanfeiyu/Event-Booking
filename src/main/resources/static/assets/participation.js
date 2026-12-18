// Keep the original form and typed values available if the request never reaches the server.
let expiryTimer;
function countdown(start = performance.getEntriesByType("navigation")[0]?.responseStart || performance.now()) {
    clearTimeout(expiryTimer);
    const timer = document.querySelector('[data-expiry]');
    if (!timer) return;
    const form = timer.closest('form');
    const end = start + Number(timer.dataset.expiry);
    function tick() {
        const seconds = Math.ceil((end - performance.now()) / 1000);
        timer.classList.toggle('field-error', seconds <= 5);
        if (seconds <= 0) {
            form.dataset.expired = 'true';
            form.querySelector('input[type=tel]').value = '';
            form.querySelector('button[type=submit]').disabled = true;
            timer.textContent = form.dataset.pending ? '正在确认签到结果…' : '二维码已过期，请重新扫描现场二维码。';
            return;
        }
        timer.textContent = '签到码剩余 ' + seconds + ' 秒';
        expiryTimer = setTimeout(tick, 150);
    }
    tick();
}
countdown();
window.addEventListener('pageshow', event => {
    if (event.persisted && document.querySelector('[data-expiry]')) location.reload();
});
document.addEventListener("submit", async event => {
    const form = event.target;
    if (!form.matches(".participation-form")) return;
    event.preventDefault();
    const submit = form.querySelector("button[type=submit]");
    if (submit.disabled) return;
    const notice = form.querySelector("[data-network-error]");
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 15000);
    form.dataset.pending = 'true';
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
        const received = performance.now();
        const result = new DOMParser().parseFromString(await response.text(), "text/html");
        const main = result.querySelector("main");
        if (!main) throw new Error();
        document.title = result.title;
        document.querySelector("main").replaceWith(main);
        countdown(received);
        main.tabIndex = -1;
        main.focus({preventScroll: true});
        window.scrollTo(0, 0);
    } catch {
        notice.textContent = "未能确认提交结果，请检查网络后重试。重复提交不会新增记录。";
        notice.hidden = false;
    } finally {
        clearTimeout(timeout);
        delete form.dataset.pending;
        submit.disabled = !!form.dataset.expired;
        if (form.dataset.expired) form.querySelector('[data-expiry]').textContent = '二维码已过期，请重新扫描现场二维码。';
    }
});
