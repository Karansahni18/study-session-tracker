package com.karan.studysessiontracker.integration.judge;

/**
 * The languages the Code Lab offers. PYTHON_ML is Python with NumPy and the usual data libraries,
 * and runs in a separate environment; it is used for the machine-learning problems.
 */
public enum CodeLanguage {

    PYTHON("Python 3", false, """
            import sys

            def solve():
                data = sys.stdin.read().split()
                # Write your solution here
                print(0)

            solve()
            """),
    JAVA("Java 17", false, """
            import java.util.*;

            public class Main {
                public static void main(String[] args) {
                    Scanner in = new Scanner(System.in);
                    // Write your solution here
                    System.out.println(0);
                }
            }
            """),
    CPP("C++ 17", false, """
            #include <bits/stdc++.h>
            using namespace std;

            int main() {
                ios::sync_with_stdio(false);
                cin.tie(nullptr);
                // Write your solution here
                cout << 0 << '\\n';
                return 0;
            }
            """),
    JAVASCRIPT("JavaScript (Node)", false, """
            const data = require('fs').readFileSync(0, 'utf8').split(/\\s+/).filter(Boolean);
            // Write your solution here
            console.log(0);
            """),
    C("C", false, """
            #include <stdio.h>

            int main(void) {
                /* Write your solution here */
                printf("0\\n");
                return 0;
            }
            """),
    GO("Go", false, """
            package main

            import (
            	"bufio"
            	"fmt"
            	"os"
            )

            func main() {
            	reader := bufio.NewReader(os.Stdin)
            	_ = reader
            	// Write your solution here
            	fmt.Println(0)
            }
            """),
    PYTHON_ML("Python 3 with NumPy", true, """
            import sys
            import numpy as np

            def solve():
                data = sys.stdin.read().split()
                # Write your solution here
                print(0)

            solve()
            """);

    private final String label;
    private final boolean machineLearning;
    private final String starterCode;

    CodeLanguage(String label, boolean machineLearning, String starterCode) {
        this.label = label;
        this.machineLearning = machineLearning;
        this.starterCode = starterCode;
    }

    public String label() {
        return label;
    }

    public boolean isMachineLearning() {
        return machineLearning;
    }

    public String starterCode() {
        return starterCode;
    }
}
