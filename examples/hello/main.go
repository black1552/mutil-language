// Package main is a scratch file for trying the plugin out.
package main

import (
	"fmt"
	"strings"
)

type Greeter struct {
	Name string
}

func (g Greeter) Greet() string {
	return fmt.Sprintf("hello, %s", strings.TrimSpace(g.Name))
}

func main() {
	names := []string{"world", " gopher "}
	for i, name := range names {
		g := Greeter{Name: name}
		fmt.Println(i, g.Greet())
	}
}
