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
