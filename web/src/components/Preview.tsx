"use client";

import { useEffect, useState } from "react";

const tabs = {
  Home: ["Needs your attention", "Continue where you left off", "Your code at a glance"],
  Repos: ["Your public and private repositories", "Files and folders", "Rendered READMEs"],
  Work: ["Assigned issues", "Open pull requests", "Reviews waiting for you"],
  Explore: ["Trending repositories", "Search GitHub", "Find people"],
};
type Tab = keyof typeof tabs;
const names = Object.keys(tabs) as Tab[];

// Displacement map: neutral grey in the middle, so only the rim of the glass bends what is behind it.
const map = `data:image/svg+xml,${encodeURIComponent(
  '<svg xmlns="http://www.w3.org/2000/svg" width="360" height="64"><linearGradient id="r"><stop stop-color="#000"/><stop offset="1" stop-color="#f00"/></linearGradient><linearGradient id="g" x2="0" y2="1"><stop stop-color="#000"/><stop offset="1" stop-color="#0f0"/></linearGradient><rect width="360" height="64" fill="url(#r)"/><rect width="360" height="64" fill="url(#g)" style="mix-blend-mode:screen"/><rect x="14" y="12" width="332" height="40" rx="20" fill="#808000" style="filter:blur(7px)"/></svg>',
)}`;

/** A working miniature of the app's floating bar: pick a tab and the glass lens glides to it. */
export default function Preview() {
  const [tab, setTab] = useState<Tab>("Home");
  const [lens, setLens] = useState(false);
  // Only Chromium can refract a backdrop with an SVG filter; others keep the frosted version.
  useEffect(() => setLens("userAgentData" in navigator), []);

  return (
    <div className="relative mx-auto w-full max-w-sm">
      <svg width="0" height="0" aria-hidden="true" className="absolute">
        <filter id="lens" x="0" y="0" width="100%" height="100%" colorInterpolationFilters="sRGB">
          <feImage href={map} width="360" height="64" preserveAspectRatio="none" result="map" />
          <feDisplacementMap in="SourceGraphic" in2="map" scale="36" xChannelSelector="R" yChannelSelector="G" />
        </filter>
      </svg>

      <ul aria-live="polite" className="space-y-3 pb-6">
        {tabs[tab].map((line) => (
          <li key={line} className="rounded-3xl border border-(--rim) px-5 py-5 text-lg font-medium">
            {line}
          </li>
        ))}
      </ul>

      <div
        role="group"
        aria-label="App sections"
        className="glass relative -mt-12 grid h-16 grid-cols-4 rounded-full p-1.5"
        style={lens ? { backdropFilter: "url(#lens) blur(2px) saturate(1.6)" } : undefined}
      >
        <span
          aria-hidden="true"
          className="absolute inset-y-1.5 left-1.5 w-[calc((100%-0.75rem)/4)] rounded-full border border-(--rim) bg-blue-500/20 transition-transform duration-500 ease-[cubic-bezier(.3,1.35,.5,1)]"
          style={{ transform: `translateX(${names.indexOf(tab) * 100}%)` }}
        />
        {names.map((n) => (
          <button
            key={n}
            type="button"
            aria-pressed={n === tab}
            onClick={() => setTab(n)}
            className="relative cursor-pointer rounded-full text-sm font-medium text-(--muted) aria-pressed:text-(--ink)"
          >
            {n}
          </button>
        ))}
      </div>
    </div>
  );
}
