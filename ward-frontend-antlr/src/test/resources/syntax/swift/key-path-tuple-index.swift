struct Score {
    var rewards: Int
}

func rewards(_ data: [(Score, String)]) -> [Int] {
    data.map(\.0.rewards)
}

func names(_ data: [(Score, String)]) -> [String] {
    data.map(\.1)
}
