// Evaluated in the plugin's WebView. null means the requested view is still rendering.
function readMangaFire(operation, offset, descending) {
    if (location.origin !== "https://mangafire.to") return null
    const one = (selector, root = document) => root.querySelector(selector)
    const all = (selector, root = document) => Array.from(root.querySelectorAll(selector))
    const text = (selector, root) => one(selector, root)?.textContent.trim() || ""
    const empty = { items: [], total: 0, limit: 1 }

    if (one(".error-state, .reader--state, .results [role=alert], .chapters__list [role=alert]")) {
        return { error: "MangaFire could not load this content. Please retry." }
    }
    if (operation === "search") {
        if (one(".results__empty")) return empty
        if (!one(".results__count strong") || one('.results [aria-busy="true"]')) return null
        const items = all(".results a.card, .results a.manga-row").map(link => ({
            id: link.pathname,
            title: text(".card__title, .manga-row__title", link),
            cover: one("img.card__img, img.manga-row__thumb", link)?.src || ""
        }))
        return items.length ? { items } : null
    }
    if (operation === "details") {
        const sync = one("#syncData")
        if (!sync || !one(".detail .hero__title")) return null
        const info = JSON.parse(sync.textContent)
        return {
            title: text(".hero__title"),
            status: one(".hero__badges .badge__dot")?.parentElement.textContent.trim() || "",
            cover: one("img.hero__img")?.src || "",
            aliases: text(".hero__alt-text").split(" / ").filter(Boolean),
            anilistId: info.anilist_id,
            malId: info.mal_id
        }
    }
    if (operation === "pages") {
        const surface = one(".reader-surface")
        if (!surface) return null

        // Only nearby images are mounted. Both the strip and paged React components
        // receive the complete ordered list as pages, each with a URL and dimensions.
        const key = Object.getOwnPropertyNames(surface).find(name => name.startsWith("__reactProps$"))
        const entries = surface[key]?.children?.props?.pages
        if (!Array.isArray(entries) || !entries.length) {
            return { error: "MangaFire's reader did not provide a complete page list." }
        }
        const pages = entries.map(page => {
            const url = Object.values(page || {}).find(value => typeof value === "string")
            return url ? new URL(url, location.href).href : ""
        })
        return { pages }
    }

    const panel = one(".chapters__panel")
    if (!panel) return null
    const language = one('button[aria-label^="Language:"]', panel)
    if (!language) return null
    const english = root => one('img.flag[src$="/gb.png"]', root)
    if (!english(language)) {
        if (language.getAttribute("aria-expanded") !== "true") {
            language.click()
            return null
        }
        const option = all('[role="option"]', panel).find(english)
        if (!option) return empty
        option.dispatchEvent(new MouseEvent("mousedown", { bubbles: true }))
        return null
    }

    const list = one(".chapters__list", panel)
    if (!list || list.matches('.chapters__list--loading, [aria-busy="true"]')) return null
    if (one(".chapters__empty", list)) return empty
    const sort = one("button.chapters__sort", panel)
    if (!sort) return null
    if (sort.classList.contains("chapters__sort--asc") === descending) {
        delete panel.kanimeWindow
        sort.click()
        return null
    }

    const links = all("a.chapter__num", list)
    if (!links.length || !links.every(english)) return null
    const buttons = all(".pagination__page", panel)
    const current = Number(text('.pagination__page[aria-current="page"]', panel) || 1)
    // The visible pager has no total. Visit the last page once to count its partial window.
    const state = panel.kanimeWindow ||= { limit: links.length }
    const last = one('button[aria-label="Last page"]', panel) || buttons[buttons.length - 1]
    if (state.total == null) {
        if (last && !last.hasAttribute("aria-current")) {
            last.click()
            return null
        }
        state.total = (current - 1) * state.limit + links.length
    }
    const target = Math.floor(offset / state.limit) + 1
    if (offset >= state.total) return { items: [], ...state }
    if (target !== current) {
        const direct = buttons.find(button => Number(button.textContent) === target)
        const button = direct || (target < current
            ? one('button[aria-label="First page"]', panel)
            : buttons[buttons.length - 1])
        if (!button) return { error: "MangaFire chapter pagination changed. Please refresh." }
        button.click()
        return null
    }
    const items = links.slice(offset % state.limit).map(link => ({
        id: link.pathname,
        number: text(".chapter__label", link).replace(/^Ch\.\s*/, ""),
        volume: text(".chapter__vol", link).replace(/^Vol\.?\s*/, ""),
        title: text(".chapter__name", link),
        group: one(".chapter__official", link) ? "Official" : "",
        language: "en"
    }))
    return { items, total: state.total, limit: state.limit - offset % state.limit }
}
