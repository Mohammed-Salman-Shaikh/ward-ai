let width = 1
struct Sales {
    static func < (lhs: Sales, rhs: Sales) -> Bool { true }
    func total<Amount>(of amount: Amount) -> Amount { amount }
}
enum User {
    case `default`
}
func label(_ language: Language, _ money: Money) -> String {
    switch language {
    case .fr: return "French"
    case .NZD: return "dollar"
    default: return ""
    }
}
func unwrap(_ value: Item?) -> Int {
    switch value {
    case .some(let item): return item.count
    case .none: return 0
    }
}
