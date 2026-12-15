document.querySelectorAll("[data-poster-link]").forEach(button => {
    const label = button.textContent;
    button.addEventListener("click", async () => {
        button.disabled = true;
        let link;
        try {
            const response = await fetch(button.dataset.posterLink, { cache: "no-store", redirect: "error" });
            if (!response.ok) throw new Error();
            link = await response.json();
        } catch {
            window.alert("无法获取海报链接，请刷新页面后检查登录状态和活动状态。");
            return;
        } finally {
            button.disabled = false;
        }
        try {
            await navigator.clipboard.writeText(link.url);
            button.textContent = link.localOnly ? "已复制，仅限本机预览" : "链接已复制";
            setTimeout(() => button.textContent = label, 2000);
        } catch {
            // 局域网 HTTP 页面可能无法使用剪贴板 API。
            window.prompt(link.localOnly ? "此链接仅限本机预览，请手动复制" : "请手动复制海报链接", link.url);
        }
    });
});
