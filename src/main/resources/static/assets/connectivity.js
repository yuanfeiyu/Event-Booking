const check = document.querySelector("[data-check-url]");
if (check) {
    const copy = check.querySelector("button");
    const status = check.querySelector("[role=status]");
    copy.addEventListener("click", async () => {
        try {
            await navigator.clipboard.writeText(check.dataset.checkUrl);
            copy.textContent = "链接已复制";
        } catch {
            window.prompt("请手动复制测试链接", check.dataset.checkUrl);
        }
    });
    async function refresh() {
        try {
            const response = await fetch(check.dataset.status, {cache: "no-store", redirect: "error"});
            if (!response.ok) throw new Error();
            const {state} = await response.json();
            if (state === "EXPIRED" || state === "INVALID") {
                status.textContent = state === "EXPIRED"
                    ? "测试已超时。请检查手机和电脑的 Wi-Fi、IP 地址及防火墙，然后重新生成。"
                    : "地址已保存或测试码已被替换，请重新生成。";
                copy.disabled = true;
                check.querySelector("img").hidden = true;
                return;
            }
            status.textContent = state === "RECEIVED" ? "已收到访问请求" : "等待手机访问";
        } catch {
            status.textContent = "无法获取反馈，请检查网络或重新登录。";
        }
        setTimeout(refresh, 2000);
    }
    refresh();
}
