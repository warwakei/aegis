const game = '1.21.11'
const minimum = '0.17.3'
const release = /^\d+\.\d+\.\d+$/
const candidate = /^(\d+\.\d+\.\d+)-rc(?:[.-]?(\d+))?$/i
function compare(a,b) {
  const x = a.split('.').map(Number), y = b.split('.').map(Number)
  return x[0]-y[0] || x[1]-y[1] || x[2]-y[2]
}
function matrix(rows) {
  const loaders = rows.filter(r => r?.intermediary?.version === game &&
    typeof r.loader?.version === 'string').map(r => r.loader)
  const stable = loaders.filter(l => l.stable === true && release.test(l.version))
    .map(l => l.version).sort(compare).at(-1)
  if (!stable || compare(stable, minimum)<0) throw Error('No stable loader for ' + game)
  const versions = [...new Set(loaders.map(l => l.version))]
  // Older releases lose the stable flag. It is not a prerelease marker.
  const history = versions.filter(v => release.test(v) && compare(v, minimum)>=0 &&
    compare(v,stable)<0).sort(compare)
  const rc = versions.map(v => v.match(candidate)).filter(m => m && compare(m[1],stable)>0)
    .sort((a,b) => compare(a[1],b[1]) || Number(b[2]||0)-Number(a[2]||0))[0]?.[0] ?? null
  return {stable,rc,history}
}
async function latest() {
  const response = await fetch('https://meta.fabricmc.net/v2/versions/loader/' + game,
    {signal: AbortSignal.timeout(30000)})
  if (!response.ok) throw Error('Fabric Meta HTTP ' + response.status)
  const plan = matrix(await response.json())
  console.log(process.argv.includes('--matrix') ? JSON.stringify(plan) : plan.stable)
}
module.exports = rows => matrix(rows).stable
module.exports.matrix = matrix
if (require.main === module) latest().catch(e => { console.error(e); process.exitCode = 1 })
