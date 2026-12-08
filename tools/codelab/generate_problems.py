"""
Builds src/main/resources/codelab/problems.json, the Code Lab's starter problem set.

Every expected output is computed by a reference solution in this file, never typed by hand,
so a test case cannot disagree with its own problem. Random tests use a fixed seed, which keeps
the generated file identical from run to run.

Run from the repository root:   python tools/codelab/generate_problems.py
"""
import json
import math
import random
from collections import Counter, deque
from pathlib import Path

random.seed(20261208)
OUTPUT = Path(__file__).resolve().parents[2] / "src" / "main" / "resources" / "codelab" / "problems.json"
PROBLEMS = []


def problem(slug, title, difficulty, category, tags, statement, solve, samples, hidden):
    """Registers a problem. `solve` maps an input string to the expected output string."""
    tests = [{"input": text, "output": solve(text), "sample": True} for text in samples]
    tests += [{"input": text, "output": solve(text), "sample": False} for text in hidden]
    PROBLEMS.append({
        "slug": slug, "title": title, "difficulty": difficulty, "category": category, "tags": tags,
        "statement": statement.strip() + "\n", "published": True, "tests": tests,
    })


def fmt(value):
    """Four decimals, refusing values where honest solutions could legitimately print something else."""
    scaled = abs(value) * 10_000
    assert abs(scaled - math.floor(scaled) - 0.5) > 1e-4, f"{value} sits on a rounding boundary"
    text = f"{value:.4f}"
    assert text != "-0.0000", f"{value} would print as negative zero"
    return text


def numbers(count, low, high):
    return [random.randint(low, high) for _ in range(count)]


# ---------------------------------------------------------------- two-sum
def solve_two_sum(text):
    data = text.split()
    n, target = int(data[0]), int(data[1])
    values = list(map(int, data[2:2 + n]))
    pairs = [(i, j) for i in range(n) for j in range(i + 1, n) if values[i] + values[j] == target]
    assert len(pairs) == 1, "the test must have exactly one answer"
    return f"{pairs[0][0]} {pairs[0][1]}\n"


def two_sum_case(n, spread):
    while True:
        values = numbers(n, -spread, spread)
        i, j = sorted(random.sample(range(n), 2))
        target = values[i] + values[j]
        count = sum(1 for a in range(n) for b in range(a + 1, n) if values[a] + values[b] == target)
        if count == 1:
            return f"{n} {target}\n{' '.join(map(str, values))}\n"


problem(
    "two-sum", "Two Sum", "EASY", "DSA", ["arrays", "hashing"],
    """
Given `n` integers and a target, find the two **different positions** whose values add up to the target.
Every test has exactly one such pair.

### Input
- Line 1: `n` and `target` (2 ≤ n ≤ 2000, values and target fit in a 64-bit integer)
- Line 2: the `n` integers

### Output
The two positions `i j` (counting from 0, with `i < j`), separated by a space.

### Example
For the values `2 7 11 15` and target `9`, positions 0 and 1 hold `2` and `7`, so the answer is `0 1`.
""",
    solve_two_sum,
    ["4 9\n2 7 11 15\n", "5 6\n3 2 4 9 -1\n"],
    ["2 0\n5 -5\n", two_sum_case(50, 1000), two_sum_case(400, 10 ** 6), two_sum_case(1500, 10 ** 9)],
)


# ---------------------------------------------------------------- valid-brackets
def solve_brackets(text):
    pairs = {")": "(", "]": "[", "}": "{"}
    stack = []
    for char in text.strip():
        if char in "([{":
            stack.append(char)
        elif not stack or stack.pop() != pairs[char]:
            return "NO\n"
    return "NO\n" if stack else "YES\n"


def balanced(length):
    opening, closing, out, stack = "([{", ")]}", [], []
    while len(out) + len(stack) < length:
        if stack and random.random() < 0.45:
            out.append(stack.pop())
        else:
            kind = random.randrange(3)
            out.append(opening[kind])
            stack.append(closing[kind])
    return "".join(out + stack[::-1])


def spoiled(text):
    position = random.randrange(len(text))
    replacement = random.choice([c for c in "()[]{}" if c != text[position]])
    return text[:position] + replacement + text[position + 1:]


problem(
    "valid-brackets", "Valid Brackets", "EASY", "DSA", ["stack", "strings"],
    """
A string contains only the characters `(`, `)`, `[`, `]`, `{` and `}`.
It is **valid** if every opening bracket is closed by the same kind of bracket, in the right order.

### Input
One line: the string (1 to 100 000 characters).

### Output
`YES` if the string is valid, otherwise `NO`.

### Example
`([]{})` is valid. `([)]` is not, because `[` is closed by `)`.
""",
    solve_brackets,
    ["([]{})\n", "([)]\n"],
    ["(\n", "}{\n", "((()))[]{}{[()]}\n", balanced(5000) + "\n", spoiled(balanced(5000)) + "\n", "(" * 3000 + ")" * 2999 + "\n"],
)


# ---------------------------------------------------------------- binary-search
def solve_binary_search(text):
    data = text.split()
    n, q = int(data[0]), int(data[1])
    values = list(map(int, data[2:2 + n]))
    position = {value: index for index, value in enumerate(values)}
    return "".join(f"{position.get(int(query), -1)}\n" for query in data[2 + n:2 + n + q])


def binary_search_case(n, q, spread):
    values = sorted(random.sample(range(-spread, spread), n))
    queries = [random.choice(values) if random.random() < 0.6 else random.randint(-spread, spread) for _ in range(q)]
    return f"{n} {q}\n{' '.join(map(str, values))}\n{' '.join(map(str, queries))}\n"


problem(
    "binary-search", "Binary Search", "EASY", "DSA", ["binary search", "arrays"],
    """
You are given `n` **distinct integers in increasing order** and `q` queries.
For each query, report where that number sits in the list, or `-1` if it is not there.

### Input
- Line 1: `n` and `q` (1 ≤ n, q ≤ 100 000)
- Line 2: the `n` sorted integers
- Line 3: the `q` query values

### Output
One line per query: the position (counting from 0), or `-1`.

Checking every element for every query is too slow for the largest tests.
""",
    solve_binary_search,
    ["5 3\n1 3 5 7 9\n7 2 1\n", "1 2\n4\n4 5\n"],
    [binary_search_case(10, 10, 50), binary_search_case(3000, 3000, 10 ** 6), binary_search_case(6000, 6000, 10 ** 9)],
)


# ---------------------------------------------------------------- max-subarray
def solve_max_subarray(text):
    data = text.split()
    values = list(map(int, data[1:1 + int(data[0])]))
    best = current = values[0]
    for value in values[1:]:
        current = max(value, current + value)
        best = max(best, current)
    return f"{best}\n"


problem(
    "max-subarray", "Maximum Subarray Sum", "MEDIUM", "DSA", ["dynamic programming", "arrays"],
    """
Find the largest sum of any **contiguous, non-empty** run of elements in an array.

### Input
- Line 1: `n` (1 ≤ n ≤ 100 000)
- Line 2: `n` integers, each between -10^9 and 10^9

### Output
The largest sum. It may not fit in 32 bits.

### Example
For `-2 1 -3 4 -1 2 1 -5 4` the best run is `4 -1 2 1`, which sums to `6`.
""",
    solve_max_subarray,
    ["9\n-2 1 -3 4 -1 2 1 -5 4\n", "3\n-5 -2 -8\n"],
    ["1\n7\n", "4\n1000000000 1000000000 1000000000 1000000000\n",
     f"4000\n{' '.join(map(str, numbers(4000, -1000, 1000)))}\n",
     f"8000\n{' '.join(map(str, numbers(8000, -10 ** 9, 10 ** 9)))}\n"],
)


# ---------------------------------------------------------------- longest-unique-substring
def solve_unique_substring(text):
    word = text.strip()
    last, start, best = {}, 0, 0
    for index, char in enumerate(word):
        if char in last and last[char] >= start:
            start = last[char] + 1
        last[char] = index
        best = max(best, index - start + 1)
    return f"{best}\n"


def letters(count, alphabet):
    return "".join(random.choice(alphabet) for _ in range(count))


problem(
    "longest-unique-substring", "Longest Substring Without Repeats", "MEDIUM", "DSA", ["sliding window", "strings"],
    """
Given a string of lowercase letters, find the length of the longest **substring** (a contiguous piece)
in which no letter appears twice.

### Input
One line: the string (1 to 100 000 lowercase letters).

### Output
The length of the longest such substring.

### Example
In `abcabcbb` the answer is `3` (for example `abc`). In `pwwkew` it is `3` (`wke`).
""",
    solve_unique_substring,
    ["abcabcbb\n", "pwwkew\n"],
    ["a\n", "bbbbbb\n", "abcdefghijklmnopqrstuvwxyz\n", letters(5000, "abcde") + "\n", letters(20000, "abcdefghijklmnopqrstuvwxyz") + "\n"],
)


# ---------------------------------------------------------------- merge-intervals
def solve_merge_intervals(text):
    data = list(map(int, text.split()))
    intervals = sorted(zip(data[1::2], data[2::2]))
    merged = []
    for left, right in intervals:
        if merged and left <= merged[-1][1]:
            merged[-1][1] = max(merged[-1][1], right)
        else:
            merged.append([left, right])
    return "".join(f"{left} {right}\n" for left, right in merged)


def interval_case(n, spread, width):
    lines = []
    for _ in range(n):
        left = random.randint(0, spread)
        lines.append(f"{left} {left + random.randint(0, width)}")
    return f"{n}\n" + "\n".join(lines) + "\n"


problem(
    "merge-intervals", "Merge Intervals", "MEDIUM", "DSA", ["sorting", "intervals"],
    """
You are given `n` closed intervals `[l, r]`. Merge every group of intervals that overlap **or touch**
(so `[1, 3]` and `[3, 5]` become `[1, 5]`) and print what is left.

### Input
- Line 1: `n` (1 ≤ n ≤ 100 000)
- Next `n` lines: `l r` with 0 ≤ l ≤ r ≤ 10^9

### Output
The merged intervals, one `l r` per line, in increasing order of `l`.

### Example
`[1,3] [2,6] [8,10] [15,18]` becomes `[1,6] [8,10] [15,18]`.
""",
    solve_merge_intervals,
    ["4\n1 3\n2 6\n8 10\n15 18\n", "3\n5 7\n1 3\n3 5\n"],
    ["1\n4 4\n", "3\n1 10\n2 3\n4 5\n", interval_case(2000, 10 ** 5, 60), interval_case(5000, 10 ** 9, 10 ** 6)],
)


# ---------------------------------------------------------------- count-islands
def solve_islands(text):
    lines = text.split()
    rows, cols = int(lines[0]), int(lines[1])
    grid = [list(row) for row in lines[2:2 + rows]]
    count = 0
    for r in range(rows):
        for c in range(cols):
            if grid[r][c] == "1":
                count += 1
                queue = deque([(r, c)])
                grid[r][c] = "0"
                while queue:
                    y, x = queue.popleft()
                    for ny, nx in ((y + 1, x), (y - 1, x), (y, x + 1), (y, x - 1)):
                        if 0 <= ny < rows and 0 <= nx < cols and grid[ny][nx] == "1":
                            grid[ny][nx] = "0"
                            queue.append((ny, nx))
    return f"{count}\n"


def grid_case(rows, cols, land):
    body = "\n".join("".join("1" if random.random() < land else "0" for _ in range(cols)) for _ in range(rows))
    return f"{rows} {cols}\n{body}\n"


problem(
    "count-islands", "Count the Islands", "MEDIUM", "DSA", ["graphs", "breadth-first search"],
    """
A map is a grid of `1` (land) and `0` (water). An **island** is a group of land cells connected
up, down, left or right (not diagonally). Count the islands.

### Input
- Line 1: `r` and `c` (1 ≤ r, c ≤ 300)
- Next `r` lines: `c` characters, each `0` or `1`, with no spaces

### Output
The number of islands.

A recursive search can run out of stack on the largest maps; a queue or an explicit stack will not.
""",
    solve_islands,
    ["4 5\n11000\n11000\n00100\n00011\n", "2 3\n101\n010\n"],
    ["1 1\n0\n", "3 3\n111\n111\n111\n", grid_case(60, 60, 0.4), grid_case(150, 150, 0.6), "120 120\n" + "\n".join("1" * 120 for _ in range(120)) + "\n"],
)


# ---------------------------------------------------------------- climbing-stairs
def solve_stairs(text):
    n = int(text)
    previous, current = 1, 1
    for _ in range(n - 1):
        previous, current = current, (previous + current) % 1_000_000_007
    return f"{current}\n"


problem(
    "climbing-stairs", "Climbing Stairs", "EASY", "DSA", ["dynamic programming"],
    """
A staircase has `n` steps. Each move you climb either 1 or 2 steps.
In how many different ways can you reach the top?

### Input
One line: `n` (1 ≤ n ≤ 100 000).

### Output
The number of ways, **modulo 1 000 000 007**.

### Example
For `n = 3` there are `3` ways: `1+1+1`, `1+2` and `2+1`.
""",
    solve_stairs,
    ["3\n", "5\n"],
    ["1\n", "2\n", "45\n", "1000\n", "100000\n"],
)


# ---------------------------------------------------------------- shortest-path
def solve_shortest_path(text):
    data = list(map(int, text.split()))
    n, m = data[0], data[1]
    graph = [[] for _ in range(n + 1)]
    for index in range(m):
        u, v = data[2 + 2 * index], data[3 + 2 * index]
        graph[u].append(v)
        graph[v].append(u)
    start, goal = data[2 + 2 * m], data[3 + 2 * m]
    distance = [-1] * (n + 1)
    distance[start] = 0
    queue = deque([start])
    while queue:
        node = queue.popleft()
        for neighbour in graph[node]:
            if distance[neighbour] == -1:
                distance[neighbour] = distance[node] + 1
                queue.append(neighbour)
    return f"{distance[goal]}\n"


def graph_case(n, m, connect_path):
    edges = set()
    if connect_path:
        order = random.sample(range(1, n + 1), n)
        for a, b in zip(order, order[1:]):
            edges.add((min(a, b), max(a, b)))
    while len(edges) < m:
        a, b = random.sample(range(1, n + 1), 2)
        edges.add((min(a, b), max(a, b)))
    body = "\n".join(f"{a} {b}" for a, b in sorted(edges))
    start, goal = random.sample(range(1, n + 1), 2)
    return f"{n} {len(edges)}\n{body}\n{start} {goal}\n"


problem(
    "shortest-path", "Shortest Path in a Network", "MEDIUM", "DSA", ["graphs", "breadth-first search"],
    """
A network has `n` computers numbered from 1 and `m` two-way cables.
Find the smallest number of cables a message must cross to get from computer `s` to computer `t`.

### Input
- Line 1: `n` and `m` (2 ≤ n ≤ 100 000, 1 ≤ m ≤ 200 000)
- Next `m` lines: `u v`, a cable between computers `u` and `v`
- Last line: `s` and `t` (different computers)

### Output
The smallest number of cables, or `-1` if `t` cannot be reached from `s`.
""",
    solve_shortest_path,
    ["5 5\n1 2\n2 3\n3 4\n4 5\n1 5\n1 4\n", "4 2\n1 2\n3 4\n1 4\n"],
    ["2 1\n1 2\n2 1\n", graph_case(40, 45, True), graph_case(300, 220, False), graph_case(2500, 4000, True)],
)


# ---------------------------------------------------------------- longest-increasing-subsequence
def solve_lis(text):
    from bisect import bisect_left
    data = text.split()
    tails = []
    for value in map(int, data[1:1 + int(data[0])]):
        position = bisect_left(tails, value)
        if position == len(tails):
            tails.append(value)
        else:
            tails[position] = value
    return f"{len(tails)}\n"


problem(
    "longest-increasing-subsequence", "Longest Increasing Subsequence", "HARD", "DSA", ["dynamic programming", "binary search"],
    """
A **subsequence** keeps some elements of an array in their original order (not necessarily next to
each other). Find the length of the longest subsequence that is **strictly increasing**.

### Input
- Line 1: `n` (1 ≤ n ≤ 100 000)
- Line 2: `n` integers between -10^9 and 10^9

### Output
The length of the longest strictly increasing subsequence.

### Example
For `10 9 2 5 3 7 101 18` one longest choice is `2 3 7 18`, so the answer is `4`.

Comparing every pair of elements is too slow for the largest tests.
""",
    solve_lis,
    ["8\n10 9 2 5 3 7 101 18\n", "5\n7 7 7 7 7\n"],
    ["1\n-4\n", f"12\n{' '.join(map(str, range(12, 0, -1)))}\n",
     f"2000\n{' '.join(map(str, numbers(2000, -500, 500)))}\n",
     f"12000\n{' '.join(map(str, numbers(12000, -10 ** 9, 10 ** 9)))}\n"],
)


# ---------------------------------------------------------------- mean-squared-error (ML)
def solve_mse(text):
    data = text.split()
    n = int(data[0])
    truth = list(map(float, data[1:1 + n]))
    predicted = list(map(float, data[1 + n:1 + 2 * n]))
    return fmt(sum((a - b) ** 2 for a, b in zip(truth, predicted)) / n) + "\n"


def decimals(count, low, high, places=2):
    return [round(random.uniform(low, high), places) for _ in range(count)]


def mse_case(n, spread):
    while True:
        text = f"{n}\n{' '.join(map(str, decimals(n, -spread, spread)))}\n{' '.join(map(str, decimals(n, -spread, spread)))}\n"
        try:
            solve_mse(text)
            return text
        except AssertionError:
            continue


problem(
    "mean-squared-error", "Mean Squared Error", "EASY", "ML", ["loss functions", "numpy"],
    """
The **mean squared error** between the true values $y$ and the predictions $\\hat{y}$ is

$$\\text{MSE} = \\frac{1}{n} \\sum_{i=1}^{n} (y_i - \\hat{y}_i)^2$$

Compute it.

### Input
- Line 1: `n` (1 ≤ n ≤ 10 000)
- Line 2: the `n` true values
- Line 3: the `n` predicted values

### Output
The MSE with **exactly 4 digits after the decimal point**, for example `0.3750`.
""",
    solve_mse,
    ["4\n3 -0.5 2 7\n2.5 0 2 8\n", "1\n1.5\n1.5\n"],
    [mse_case(10, 5), mse_case(500, 100), mse_case(3000, 1000)],
)


# ---------------------------------------------------------------- softmax (ML)
def solve_softmax(text):
    data = text.split()
    values = list(map(float, data[1:1 + int(data[0])]))
    top = max(values)
    exps = [math.exp(value - top) for value in values]
    total = sum(exps)
    return " ".join(fmt(value / total) for value in exps) + "\n"


def softmax_case(n, low, high):
    while True:
        text = f"{n}\n{' '.join(map(str, decimals(n, low, high)))}\n"
        try:
            solve_softmax(text)
            return text
        except AssertionError:
            continue


problem(
    "softmax", "Softmax", "EASY", "ML", ["activation functions", "numpy"],
    """
**Softmax** turns a list of scores into probabilities that add up to 1:

$$\\text{softmax}(x)_i = \\frac{e^{x_i}}{\\sum_j e^{x_j}}$$

### Input
- Line 1: `n` (1 ≤ n ≤ 1000)
- Line 2: the `n` scores, each between -2000 and 2000

### Output
The `n` probabilities on one line, separated by spaces, each with **exactly 4 digits after the decimal point**.

Scores can be large. Computing $e^{1000}$ directly overflows, so subtract the largest score from every
score first: the result is the same and nothing overflows.
""",
    solve_softmax,
    ["3\n1 2 3\n", "2\n0 0\n"],
    ["1\n-7.5\n", "3\n1000 1001 1002\n", softmax_case(6, -3, 3), softmax_case(40, -1500, -1490), softmax_case(200, 990, 1000)],
)


# ---------------------------------------------------------------- gradient-descent-step (ML)
def solve_gradient_step(text):
    data = text.split()
    n, rate = int(data[0]), float(data[1])
    xs = list(map(float, data[2:2 + n]))
    ys = list(map(float, data[2 + n:2 + 2 * n]))
    w, b = float(data[2 + 2 * n]), float(data[3 + 2 * n])
    errors = [w * x + b - y for x, y in zip(xs, ys)]
    grad_w = 2 / n * sum(error * x for error, x in zip(errors, xs))
    grad_b = 2 / n * sum(errors)
    return f"{fmt(w - rate * grad_w)} {fmt(b - rate * grad_b)}\n"


def gradient_case(n, rate):
    while True:
        xs, ys = decimals(n, -5, 5), decimals(n, -10, 10)
        text = (f"{n} {rate}\n{' '.join(map(str, xs))}\n{' '.join(map(str, ys))}\n"
                f"{round(random.uniform(-2, 2), 2)} {round(random.uniform(-2, 2), 2)}\n")
        try:
            solve_gradient_step(text)
            return text
        except AssertionError:
            continue


problem(
    "gradient-descent-step", "One Step of Gradient Descent", "MEDIUM", "ML", ["linear regression", "optimisation", "numpy"],
    """
A straight-line model predicts $\\hat{y} = w x + b$. Its loss on `n` points is the mean squared error

$$L = \\frac{1}{n} \\sum_{i=1}^{n} (w x_i + b - y_i)^2$$

Take **one step of gradient descent** with learning rate $\\alpha$:

$$w \\leftarrow w - \\alpha \\frac{\\partial L}{\\partial w}, \\qquad b \\leftarrow b - \\alpha \\frac{\\partial L}{\\partial b}$$

Both gradients are computed from the *old* `w` and `b`.

### Input
- Line 1: `n` and the learning rate (1 ≤ n ≤ 5000)
- Line 2: the `n` values of `x`
- Line 3: the `n` values of `y`
- Line 4: the current `w` and `b`

### Output
The new `w` and `b`, separated by a space, each with **exactly 4 digits after the decimal point**.
""",
    solve_gradient_step,
    ["3 0.1\n1 2 3\n2 4 6\n0 0\n", "2 0.5\n0 2\n1 5\n2 1\n"],
    [gradient_case(1, 0.01), gradient_case(25, 0.05), gradient_case(800, 0.001), gradient_case(4000, 0.01)],
)


# ---------------------------------------------------------------- knn-classify (ML)
def solve_knn(text):
    data = text.split()
    n, k = int(data[0]), int(data[1])
    points = [(float(data[2 + 3 * i]), float(data[3 + 3 * i]), int(data[4 + 3 * i])) for i in range(n)]
    qx, qy = float(data[2 + 3 * n]), float(data[3 + 3 * n])
    ranked = sorted(((px - qx) ** 2 + (py - qy) ** 2, label) for px, py, label in points)
    assert k == n or ranked[k - 1][0] < ranked[k][0] - 1e-9, "the k-th neighbour must not be tied on distance"
    votes = Counter(label for _, label in ranked[:k])
    most = max(votes.values())
    return f"{min(label for label, count in votes.items() if count == most)}\n"


def knn_case(n, k, classes):
    while True:
        rows = [f"{round(random.uniform(-50, 50), 2)} {round(random.uniform(-50, 50), 2)} {random.randrange(classes)}" for _ in range(n)]
        text = f"{n} {k}\n" + "\n".join(rows) + f"\n{round(random.uniform(-50, 50), 2)} {round(random.uniform(-50, 50), 2)}\n"
        try:
            solve_knn(text)
            return text
        except AssertionError:
            continue


problem(
    "knn-classify", "k-Nearest Neighbours", "MEDIUM", "ML", ["classification", "numpy"],
    """
You have `n` labelled points in the plane and one new point to classify.
Find the `k` labelled points **closest** to it (straight-line distance) and give it the label that
appears most often among them. If several labels tie, choose the **smallest** label.

### Input
- Line 1: `n` and `k` (1 ≤ k ≤ n ≤ 5000)
- Next `n` lines: `x y label`, where `label` is a whole number from 0 to 9
- Last line: `x y` of the point to classify

No test has two points tied for being the `k`-th closest.

### Output
The predicted label.
""",
    solve_knn,
    ["5 3\n0 0 0\n1 0 0\n0 1 1\n5 5 1\n6 5 1\n0.2 0.1\n", "4 4\n0 0 2\n1 1 2\n2 2 1\n3 3 1\n9 9\n"],
    ["1 1\n3 4 7\n0 0\n", knn_case(30, 5, 3), knn_case(600, 15, 4), knn_case(3000, 51, 10)],
)


if __name__ == "__main__":
    slugs = [item["slug"] for item in PROBLEMS]
    assert len(slugs) == len(set(slugs)), "slugs must be unique"
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps(PROBLEMS, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
    size = OUTPUT.stat().st_size / 1024
    print(f"{len(PROBLEMS)} problems, {sum(len(item['tests']) for item in PROBLEMS)} tests, {size:.0f} KB -> {OUTPUT}")
