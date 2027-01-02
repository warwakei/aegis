const game = '1.21.11'
function select(rows) {
  const versions = rows.filter(r => r.intermediary?.version === game &&
    r.loader?.stable === true && /^\d+\.\d+\.\d+$/.test(r.loader.version))
    .map(r => r.loader.version)
  if (!versions.length) throw Error('No stable loader for ' + game)
  return versions.sort((a,b) => a.localeCompare(b, 'en', {numeric:true})).at(-1)
}
async function latest() {
  const response = await fetch('https://meta.fabricmc.net/v2/versions/loader/' + game,
    {signal: AbortSignal.timeout(30000)})
  if (!response.ok) throw Error('Fabric Meta HTTP ' + response.status)
  console.log(select(await response.json()))
}
module.exports = select
if (require.main === module) latest().catch(e => { console.error(e); process.exitCode = 1 })
