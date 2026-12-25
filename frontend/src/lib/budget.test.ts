import { describe, expect, it } from 'vitest'
import {
  amountText, averageHint, categoryEquation, categoryLine, categoryQuestion, dayLabel, fixedEquation, hasBudget, incomeEquation, limitsEquation,
  parseDay, roundSuggestion, spentEquation, spentShare, unassignedEquation, unassignedLine,
} from './budget'
import type { Budget, CategoryBudget, FixedExpense } from './types'

const plain = (s: string) => s.replace(/[  ]/g, ' ')
const cat = (c: Partial<CategoryBudget>): CategoryBudget => ({
  categoryId: 1, name: 'Food', color: '#000', limit: 100, fixed: 0, planned: 100, spent: 40, averageSpent: 50,
  percent: 40, status: 'OK', ...c,
})
const rent: FixedExpense = { id: 1, name: 'Rent', amount: 600, categoryId: 9, categoryName: 'Housing', categoryColor: '#000', dayOfMonth: 1 }
const budget = (b: Partial<Budget>): Budget => ({
  month: '2026-12', expectedIncome: null, suggestedIncome: 0, fixedTotal: 0, limitsTotal: 0, planned: 0,
  unassigned: null, spent: 0, categories: [cat({ limit: null, planned: null })], fixedExpenses: [], ...b,
})

describe('amountText', () => {
  it('writes amounts the way they are typed', () => {
    expect(amountText(1234.5)).toBe('1234,5')
    expect(amountText(null)).toBe('')
    expect(amountText(0)).toBe('')
  })
})

describe('roundSuggestion', () => {
  it('rounds up to 5 € below 100 € and to 10 € above', () => {
    expect(roundSuggestion(47.2)).toBe(50)
    expect(roundSuggestion(50)).toBe(50)
    expect(roundSuggestion(231)).toBe(240)
    expect(roundSuggestion(0)).toBe(0)
  })
})

describe('categoryQuestion', () => {
  it('asks plainly without fixed expenses', () => {
    expect(categoryQuestion(cat({}), [rent])).toBe('How much do you expect to spend on Food each month?')
  })
  it('mentions the fixed expenses of the category', () => {
    expect(plain(categoryQuestion(cat({ categoryId: 9, name: 'Housing', fixed: 600 }), [rent])))
      .toBe('Besides your fixed 600,00 € (Rent), how much more do you expect to spend on Housing each month?')
  })
})

describe('averageHint', () => {
  it('says what the last months looked like', () => {
    expect(plain(averageHint(50))).toBe('You spent about 50,00 € a month over the last 3 months.')
    expect(plain(averageHint(1600, 'earned'))).toBe('You earned about 1.600,00 € a month over the last 3 months.')
    expect(averageHint(0)).toBe('Nothing spent in the last 3 months.')
  })
})

describe('categoryLine', () => {
  it('shows what is left, what is over, or that there is no limit', () => {
    expect(plain(categoryLine(cat({})))).toBe('60,00 € left · 40,00 € of 100,00 €')
    expect(plain(categoryLine(cat({ spent: 130, status: 'OVER' })))).toBe('30,00 € over · 130,00 € of 100,00 €')
    expect(plain(categoryLine(cat({ planned: null, limit: null, status: 'NO_BUDGET' })))).toBe('40,00 € spent · no limit set')
    expect(categoryLine(cat({ planned: null, limit: null, spent: 0, status: 'NO_BUDGET' }))).toBe('No limit set')
  })
})

describe('unassignedLine', () => {
  it('asks for the income first', () => {
    expect(unassignedLine({ unassigned: null, planned: 700 })).toMatch(/expected income/)
  })
  it('warns when the budget plans more than comes in', () => {
    expect(plain(unassignedLine({ unassigned: -120, planned: 1920 }))).toBe('Your budget plans 120,00 € more than you expect to earn.')
  })
  it('says what is left', () => {
    expect(plain(unassignedLine({ unassigned: 1065, planned: 735 }))).toBe('1.065,00 € a month left unassigned after your budget.')
  })
})

describe('hasBudget', () => {
  it('is false until something is answered', () => {
    expect(hasBudget(budget({}))).toBe(false)
    expect(hasBudget(budget({ expectedIncome: 1800 }))).toBe(true)
    expect(hasBudget(budget({ fixedExpenses: [rent] }))).toBe(true)
    expect(hasBudget(budget({ categories: [cat({})] }))).toBe(true)
  })
})

describe('parseDay', () => {
  it('reads a day of the month, empty for none', () => {
    expect(parseDay(' 5 ')).toBe(5)
    expect(parseDay('')).toBeNull()
    expect(parseDay('0')).toBeUndefined()
    expect(parseDay('32')).toBeUndefined()
    expect(parseDay('1.5')).toBeUndefined()
  })
})

describe('dayLabel', () => {
  it('uses English ordinals', () => {
    expect(dayLabel(1)).toBe('on the 1st')
    expect(dayLabel(2)).toBe('on the 2nd')
    expect(dayLabel(11)).toBe('on the 11th')
    expect(dayLabel(22)).toBe('on the 22nd')
    expect(dayLabel(23)).toBe('on the 23rd')
  })
})

// The budget from the browser check: 990 income, Rent 600, limits 20 + 95 + 15.
const december = budget({
  expectedIncome: 990, suggestedIncome: 989.93, fixedTotal: 600, limitsTotal: 130, planned: 730, unassigned: 260, spent: 160.1,
  fixedExpenses: [rent],
  categories: [
    cat({ categoryId: 9, name: 'Housing', limit: null, fixed: 600, planned: 600, spent: 0, percent: 0 }),
    cat({ categoryId: 2, name: 'Entertainment', limit: 20, planned: 20, spent: 0, percent: 0 }),
    cat({ categoryId: 3, name: 'Food', limit: 95, planned: 95, spent: 23.2, percent: 24 }),
    cat({ categoryId: 4, name: 'Subscriptions', limit: 15, planned: 15, spent: 62.1, percent: 414, status: 'OVER' }),
    cat({ categoryId: 5, name: 'Health', limit: null, planned: null, spent: 0, percent: null, status: 'NO_BUDGET' }),
  ],
})

describe('equations', () => {
  it('income: the answer, and where the suggestion comes from', () => {
    const e = incomeEquation(december)
    expect(plain(e.numbers ?? '')).toBe('990,00 €')
    expect(plain(e.note ?? '')).toContain('total income ÷ 3 = 989,93 €')
    expect(incomeEquation(budget({})).numbers).toBe('Not answered yet')
  })
  it('fixed expenses: each one added up', () => {
    expect(plain(fixedEquation(december).numbers ?? '')).toBe('Rent 600,00 € = 600,00 €')
    expect(plain(fixedEquation(budget({})).numbers ?? '')).toBe('No fixed expenses yet = 0,00 €')
  })
  it('category limits: only categories with a limit, fixed expenses left out', () => {
    expect(plain(limitsEquation(december).numbers ?? ''))
      .toBe('Entertainment 20,00 € + Food 95,00 € + Subscriptions 15,00 € = 130,00 €')
  })
  it('left unassigned: income minus fixed minus limits', () => {
    expect(unassignedEquation(december).formula).toBe('Expected income − Fixed expenses − Category limits')
    expect(plain(unassignedEquation(december).numbers ?? '')).toBe('990,00 € − 600,00 € − 130,00 € = 260,00 €')
    expect(unassignedEquation(budget({})).numbers).toBeNull()
  })
  it('share spent: spent over fixed plus limits', () => {
    expect(spentShare(december)).toBe(22)
    expect(plain(spentEquation(december).numbers ?? '')).toBe('160,10 € ÷ (600,00 € + 130,00 €) = 22%')
    expect(spentEquation(budget({})).numbers).toBeNull()
  })
  it('a category: spent over its fixed expenses plus its limit', () => {
    const [housing, , , subscriptions, health] = december.categories
    expect(plain(categoryEquation(subscriptions).numbers ?? '')).toBe('62,10 € ÷ (0,00 € + 15,00 €) = 414%')
    expect(plain(categoryEquation(housing).numbers ?? '')).toBe('0,00 € ÷ (600,00 € + 0,00 €) = 0%')
    expect(categoryEquation(health).numbers).toBeNull()
    expect(categoryEquation(cat({ limit: 0, planned: 0, spent: 5, percent: null, status: 'OVER' })).note).toMatch(/0 €/)
  })
})
