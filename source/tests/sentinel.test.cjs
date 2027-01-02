const test = require('node:test')
const assert = require('node:assert/strict')
const select = require('../gradle/sentinel/latest.cjs')
const row = (version, stable=true, game='1.21.11') => ({loader:{version,stable},intermediary:{version:game}})
test('sorts versions numerically regardless of API ordering', () =>
  assert.equal(select([row('0.20.10'),row('0.20.9'),row('0.18.4')]), '0.20.10'))
test('ignores unstable releases and other game versions', () =>
  assert.equal(select([row('0.21.1',false),row('0.22.0',true,'1.21.1'),row('0.20.1')]),'0.20.1'))
test('rejects invalid metadata instead of silently falling back', () =>
  assert.throws(() => select([{},row(''),row('latest'),row('0.20.1','false')]),/No stable/))
test('requires a result', () => assert.throws(() => select([]),/No stable/))
test('selects the highest RC of the next release numerically', () => {
  const rows = [row('0.20.1'), ...['0.20.1-rc9','0.21.0-rc.2','0.21.0-rc.10','0.22.0-rc1'].map(v => row(v,false))]
  assert.equal(select.matrix(rows).rc,'0.21.0-rc.10')
})
test('unflagged versions and snapshots are not RCs', () =>
  assert.equal(select.matrix([row('0.20.1'),row('0.20.2',false),row('0.20.2-beta.1',false),
    row('0.21.0-SNAPSHOT',false),row('0.20.2-rc.1',false,'26.3')]).rc,null))
test('keeps historical releases once, including the minimum', () =>
  assert.deepEqual(select.matrix([row('0.20.1'), row('0.18.6',false),row('0.17.3',false),
    row('0.17.2',false),row('0.18.6',false),row('0.19.0-rc1',false)]).history,['0.17.3','0.18.6']))
test('supports RC naming variants and rejects invalid coordinates', () => {
  for (const suffix of ['rc','rc1','RC.3','rc-4'])
    assert.equal(select.matrix([row('0.20.1'),row('0.20.2-'+suffix,false)]).rc,'0.20.2-'+suffix)
  assert.equal(select.matrix([row('0.20.1'),row('0.21.0-rc1:bad',false)]).rc,null)
})
