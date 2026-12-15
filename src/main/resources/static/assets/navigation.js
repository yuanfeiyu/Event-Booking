const toggle = document.querySelector(".nav-toggle");
const narrow = matchMedia("(max-width: 900px)");
const root = document.body;
function setMenu(open) {
    root.classList.toggle("drawer-open", narrow.matches && open);
    root.classList.toggle("rail", !narrow.matches && !open);
    toggle.setAttribute("aria-expanded", String(open));
}
function resetMenu() {
    setMenu(!narrow.matches && localStorage.getItem("campus.menu") !== "closed");
}
toggle.addEventListener("click", () => {
    const open = toggle.getAttribute("aria-expanded") !== "true";
    setMenu(open);
    if (!narrow.matches) localStorage.setItem("campus.menu", open ? "open" : "closed");
});
document.querySelector(".nav-shade").addEventListener("click", () => setMenu(false));
document.addEventListener("keydown", event => {
    if (event.key === "Escape" && narrow.matches) {
        setMenu(false);
        toggle.focus();
    }
});
narrow.addEventListener("change", resetMenu);
resetMenu();
