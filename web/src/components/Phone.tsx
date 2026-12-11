/** A live preview of the app: two screens, switched with plain CSS (no client script). */
export default function Phone() {
  return (
    <div className="stage">
      <input type="radio" name="view" id="v-home" defaultChecked aria-label="Show the home screen" />
      <input type="radio" name="view" id="v-repo" aria-label="Show a repository" />
      <div className="device">
        <div className="screen">
          <span className="island" />

          <div className="view home">
            <div className="glass line">
              <div><small>Good morning</small><strong className="big">Alex</strong><small>Friday, 11 December</small></div>
              <span className="ava">A</span>
            </div>
            <b>Needs your attention</b>
            <div className="three">
              {[["0", "Issues", "#14b8a6"], ["2", "Open PRs", "#8b5cf6"], ["1", "Reviews", "#3b82f6"]].map(([n, label, color]) => (
                <div key={label} className="glass"><span className="dot" style={{ background: color }} /><strong>{n}</strong><small>{label}</small></div>
              ))}
            </div>
            <b>Your code at a glance</b>
            <div className="glass line">
              <span className="donut" />
              <div>
                <div><span className="dot" style={{ background: "#a97bff" }} />Kotlin 58%</div>
                <div><span className="dot" style={{ background: "#3178c6" }} />TypeScript 24%</div>
                <div><span className="dot" style={{ background: "#e8c547" }} />JavaScript 18%</div>
              </div>
            </div>
            <div className="glass"><b>alex/weather</b><br /><small>Kotlin, updated 5 minutes ago</small></div>
          </div>

          <div className="view repo">
            <div><b style={{ fontSize: "1rem" }}>alex/weather</b><br /><small>A forecast app for slow connections</small></div>
            <div className="three btns"><span>Star</span><span>Fork</span><span>Find</span></div>
            <div className="glass three">
              {[["48", "Stars"], ["6", "Forks"], ["2", "Issues"]].map(([n, label]) => (
                <div key={label}><strong>{n}</strong><small>{label}</small></div>
              ))}
            </div>
            <div className="langs"><span style={{ flex: 8, background: "#a97bff" }} /><span style={{ flex: 2, background: "#3178c6" }} /></div>
            <div className="glass">
              <b style={{ fontSize: "1rem" }}>Weather</b>
              <p>Forecasts that still load on a weak signal.</p>
              <div className="tip"><b>Tip</b>Pull down to refresh the forecast.</div>
              <pre>{"git clone alex/weather\n./gradlew assembleDebug"}</pre>
            </div>
          </div>

          <div className="tabs">
            <label htmlFor="v-home">Home</label>
            <label htmlFor="v-repo">Repository</label>
          </div>
        </div>
      </div>
    </div>
  );
}
