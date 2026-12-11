"use client";

import { useEffect, useState } from "react";

type Tone = "open" | "merged" | "fail" | "neutral";
type Item = { title: string; meta: string; tag?: [string, Tone] };

const screens: Record<string, { heading: string; items: Item[] }> = {
  Home: {
    heading: "Good evening",
    items: [
      { title: "Review requested: fix token refresh", meta: "gitplay/app #142", tag: ["Review", "neutral"] },
      { title: "CI failed on main", meta: "gitplay/web · 3 min ago", tag: ["Failed", "fail"] },
      { title: "Continue: src/app/page.tsx", meta: "gitplay/web · main" },
      { title: "2 new stars on gitplay/app", meta: "Today" },
      { title: "Release build passed", meta: "gitplay/app · 6m 02s", tag: ["Passed", "open"] },
    ],
  },
  Repos: {
    heading: "Repositories",
    items: [
      { title: "gitplay/app", meta: "Kotlin · 128 stars" },
      { title: "gitplay/web", meta: "TypeScript · 41 stars" },
      { title: "dotfiles", meta: "Shell · private" },
      { title: "notes", meta: "Markdown · private" },
      { title: "gitplay/docs", meta: "Markdown · 9 stars" },
    ],
  },
  Work: {
    heading: "Your work",
    items: [
      { title: "Keep sign-in code after rotation", meta: "gitplay/app #148", tag: ["Open", "open"] },
      { title: "Add run notifications", meta: "gitplay/app #139", tag: ["Merged", "merged"] },
      { title: "Crash when opening empty repo", meta: "gitplay/app #144", tag: ["Open", "open"] },
      { title: "Update OAuth scopes", meta: "gitplay/web #31", tag: ["Open", "open"] },
      { title: "Bump Compose BOM", meta: "gitplay/app #150", tag: ["Merged", "merged"] },
    ],
  },
  Explore: {
    heading: "Explore",
    items: [
      { title: "Search repositories, people and code", meta: "Type to search" },
      { title: "Trending today", meta: "Repositories" },
      { title: "Developers to follow", meta: "People" },
      { title: "Topics: android, compose", meta: "Browse" },
      { title: "Starred repositories", meta: "Your stars" },
    ],
  },
};
const names = Object.keys(screens);

// Displacement map: neutral grey in the middle, so only the rim of the glass bends what is behind it.
const map = `data:image/svg+xml,${encodeURIComponent(
  '<svg xmlns="http://www.w3.org/2000/svg" width="360" height="64"><linearGradient id="r"><stop stop-color="#000"/><stop offset="1" stop-color="#f00"/></linearGradient><linearGradient id="g" x2="0" y2="1"><stop stop-color="#000"/><stop offset="1" stop-color="#0f0"/></linearGradient><rect width="360" height="64" fill="url(#r)"/><rect width="360" height="64" fill="url(#g)" style="mix-blend-mode:screen"/><rect x="14" y="12" width="332" height="40" rx="20" fill="#808000" style="filter:blur(7px)"/></svg>',
)}`;

/** A working miniature of the app: pick a tab and the glass lens glides to it. */
export default function PhoneDemo() {
  const [tab, setTab] = useState("Home");
  const [lens, setLens] = useState(false);
  // Only Chromium can refract a backdrop with an SVG filter; others keep the frosted version.
  useEffect(() => setLens("userAgentData" in navigator), []);
  const screen = screens[tab];

  return (
    <div className="phone-stage">
      <svg width="0" height="0" aria-hidden="true" className="absolute">
        <filter id="lens" x="0" y="0" width="100%" height="100%" colorInterpolationFilters="sRGB">
          <feImage href={map} width="360" height="64" preserveAspectRatio="none" result="map" />
          <feDisplacementMap in="SourceGraphic" in2="map" scale="36" xChannelSelector="R" yChannelSelector="G" />
        </filter>
      </svg>
      <div className="phone" role="group" aria-label="Interactive preview of the GitPlay app">
        <div className="screen">
          <span className="notch" aria-hidden="true" />
          <div className="status" aria-hidden="true"><span>9:41</span><span>5G</span></div>
          <div className="feed" aria-live="polite">
            <h3>{screen.heading}</h3>
            <ul>
              {screen.items.map((it) => (
                <li key={it.title} className="row glass">
                  <b>{it.title}</b>
                  <small>
                    {it.tag && <span className="pill" style={{ background: `var(--${it.tag[1]})` }}>{it.tag[0]}</span>}
                    {it.meta}
                  </small>
                </li>
              ))}
            </ul>
          </div>
          <div
            className="tab-nav glass"
            style={lens ? { backdropFilter: "url(#lens) blur(2px) saturate(1.8)" } : undefined}
          >
            <span className="lens" aria-hidden="true" style={{ transform: `translateX(${names.indexOf(tab) * 100}%)` }} />
            {names.map((n) => (
              <button key={n} type="button" aria-pressed={n === tab} onClick={() => setTab(n)}>{n}</button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
