import test from 'node:test'
import assert from 'node:assert/strict'
import { parseNumber } from '../src/utils/reportNumber.js'

test('normalize prefix', () => assert.equal(parseNumber(' rp20261126350665 '), 'RP20261126350665'))
test('reject unsafe and incomplete numbers', () => {
  for (const x of [null, [], '', 'RP12', 'RP202611263506650', '../RP20261126350665', 'RP20261126350665?'])
    assert.equal(parseNumber(x), '')
})

test('extract one identifier without navigating', () => {
  const link = 'https://example.org/verify?reportNo=RP20261126350665'
  assert.equal(parseNumber(link), 'RP20261126350665')
  assert.equal(parseNumber(link + '&reportNo=a'), '')
  assert.equal(parseNumber(link.replace('verify','login')), '')
  assert.equal(parseNumber('http://'), '')
})
