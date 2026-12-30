/*
 Syntax is distributed under the Revised, or 3-clause BSD license
 ===============================================================================
 Copyright (c) 1985, 2012, 2016, 2026, 2027, Jaime Garza
 All rights reserved.

 Redistribution and use in source and binary forms, with or without
 modification, are permitted provided that the following conditions are met:
     * Redistributions of source code must retain the above copyright
       notice, this list of conditions and the following disclaimer.
     * Redistributions in binary form must reproduce the above copyright
       notice, this list of conditions and the following disclaimer in the
       documentation and/or other materials provided with the distribution.
     * Neither the name of the copyright holder nor the
       names of its contributors may be used to endorse or promote products
       derived from this software without specific prior written permission.

 THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER BE LIABLE FOR ANY
 DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 ===============================================================================
*/
package me.jaimegarza.syntax.language;

import java.util.ArrayList;
import java.util.List;

import me.jaimegarza.syntax.EmbeddedCodeProcessor;
import me.jaimegarza.syntax.Lexer;
import me.jaimegarza.syntax.model.parser.Action;
import me.jaimegarza.syntax.model.parser.ErrorToken;
import me.jaimegarza.syntax.model.parser.GoTo;
import me.jaimegarza.syntax.model.parser.NonTerminal;
import me.jaimegarza.syntax.model.parser.Rule;
import me.jaimegarza.syntax.model.parser.State;
import me.jaimegarza.syntax.model.parser.Terminal;
import me.jaimegarza.syntax.util.FormattingPrintStream;

/**
 * Routines for supporting the Rust language.
 *
 * Modeled method-by-method on Java.java so the two can be diffed.
 * Where Rust forces a divergence it is noted inline and in the
 * accompanying README. The main ones:
 *
 * - The generated parser is not a class the user opens in %{ %}.
 *   Tables are module-level const items and the runtime state lives
 *   in a generated struct Parser (declared by the skeleton) with a
 *   pub user: UserState field; the grammar defines UserState in
 *   its %{ %} block. The lexer and the code generator are emitted
 *   as impl Parser blocks; Rust allows several impl blocks and
 *   item order does not matter, which suits the order Syntax emits
 *   things in. User hooks (get_next_char, unget_char,
 *   parser_error) are inherent methods the user adds in the
 *   trailer in another impl Parser block.
 * - switch/case/break becomes match with block arms; there is no
 *   fallthrough, and the match is made exhaustive with a _ arm.
 * - static final int becomes const; arrays become [T; N] consts
 *   (lengths are known at generation time).
 * - Inner classes (TokenDef, Parser, Action, Goto, Grammar)
 *   become plain structs with struct-literal construction. The
 *   packed-table row struct is called ParserState, since Parser
 *   is the runtime struct.
 * - Names are snake_case for functions and fields, SCREAMING_SNAKE
 *   for consts, PascalCase for types.
 * - The value stack is a Vec&lt;StackElement&gt; pre-sized to
 *   STACK_DEPTH, indexed through stack_top exactly as in Java,
 *   so the stxstack fragment keeps its shape. StackElement must
 *   therefore be Clone + Default.
 *
 * @author jaimegarza@gmail.com
 *
 */
public class Rust extends BaseLanguageSupport {

  @Override
  public String getLanguageCode() {
    return "rust";
  }

  @Override
  public String getId() {
    return "r";
  }

  @Override
  public String getExtensionSuffix() {
    return ".rs";
  }

  @Override
  public String getIncludeExtensionSuffix() {
    // Java uses "Intf.java" (name + Intf). The Rust analogue keeps
    // the module name snake_case: foo.sy -> foo.rs + foo_intf.rs.
    // The include file is meant to be pulled in with include! or
    // declared as a module by the user; Syntax does not emit that.
    return "_intf.rs";
  }

  @Override
  public int getNumberOfSpacesPerIndent() {
    return 4; // rustfmt
  }

  @Override
  public int generateCaseStart(int lineNumber, String label, String comment) {
    indent(environment.output, environment.getIndent() + 1);
    environment.output.printf("// %s\n", comment);
    indent(environment.output, environment.getIndent() + 1);
    // A match arm with a block body. No fallthrough in Rust, so
    // each rule action is self-contained (Java relied on break).
    environment.output.printf("%s => {\n", label);
    String i = indent(environment.output, environment.getIndent() + 2);
    return i.length();
  }

  @Override
  public void generateCaseEnd() {
    environment.output.println();
    indent(environment.output, environment.getIndent() + 1);
    environment.output.printf("}\n");
  }

  @Override
  public void generateLexerHeader(List<String> modes) {
    environment.output.println();
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("// LexicalRecognizer\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("impl Parser {\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("fn parser_element(&mut self, initialize: bool) -> i32 {\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("if initialize {\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("    self.current_char = self.get_next_char(true);\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("}\n\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("self.lexical_value = StackElement::default();\n\n");

    if (environment.lexerModes.size() > 1) {
      indent(environment.output, environment.getIndent());
      environment.output.println("match self.parser_element_mode {\n");
    } else {
      environment.output.println(environment.lexerModes.get("default").getWriter().toString());
    }
  }

  @Override
  public void generateLexerModeDefinition(String lexerMode, int index) {
    indent(environment.include, environment.getIndent() - 2);
    environment.include.println("const " + computeModeName(lexerMode).toUpperCase() + "_LEXER_MODE: i32 = " + index + ";");
  }

  @Override
  public void generateLexerModeCase(String lexerMode, int index) {
    indent(environment.output, environment.getIndent() + 1);
    environment.output.println(computeModeName(lexerMode).toUpperCase() + "_LEXER_MODE => return self.parser_element_" + computeModeName(lexerMode) + "(),");
    environment.output.println();
  }

  @Override
  public void generateLexerModeHeader(String lexerMode) {
    environment.output.println();
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("impl Parser {\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("fn parser_element_" + computeModeName(lexerMode) + "(&mut self) -> i32 {\n");
  }

  @Override
  public String getLexerModeRoutine(String lexerMode) {
    return "fn parser_element_" + computeModeName(lexerMode) + "(&mut self) -> i32";
  }

  @Override
  public void generateLexerModeFooter(String lexerMode) {
    if (environment.lexerModes.size() > 1) {
      indent(environment.output, environment.getIndent());
      environment.output.printf("0 // UNKNOWN\n");
    } else {
      environment.output.println();
    }
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("}\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("}\n");
  }

  @Override
  public void generateLexerFooter() {
    if (environment.lexerModes.size() > 1) {
      indent(environment.output, environment.getIndent() + 1);
      environment.output.println("_ => {}");
      indent(environment.output, environment.getIndent());
      environment.output.println("}");
      environment.output.println();
    }
    indent(environment.output, environment.getIndent());
    environment.output.printf("0 // UNKNOWN\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("}\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("}\n");
  }

  @Override
  public boolean generateLexerCode(FormattingPrintStream output, String lexerMode, Lexer lexer, Terminal token, int additionalIndent) {
    return super.generateLexerCode(output, lexerMode, lexer, token, additionalIndent - 1);
  }

  @Override
  protected void appendDollarRuleSuffix(Lexer lexer, StringBuilder tail) {
    if (cloneDollarReference(lexer, tail)) {
      environment.output.print(".clone()");
    }
  }

  /**
   * Rule actions, with automatic cloning of $ references.
   * 
   * Decide whether the $ reference just emitted is read as a
   * value (clone it) or used as a place (leave it). Peeks at
   * the characters following the reference and pushes them
   * back, so the action scanner sees them again unchanged.
   * 
   * A $ reference expands to a place expression,
   * self.stack[...].field. Reading a non-Copy field (String,
   * Vec, Option, ...) out of the stack would move it, and
   * borrowing it while calling a &amp;mut self.user method is a
   * borrow error, so grammar authors previously had to write
   * $TOKEN.clone() everywhere. Instead, this code of the 
   * action scanner appends .clone() after a $ reference read as
   * a value, so actions write plain $TOKEN. Cloning a Copy 
   * field (i32, bool, char) is harmless; the emitter does not 
   * know the Rust type behind a %declare name, so every value 
   * read is cloned.
   *
   * No clone is emitted where the reference is used as a
   * place, detected by looking ahead past whitespace:
   *   - assignment target:      $GroupToken = ...;
   *   - compound assignment:    $value += 1;  (also -= *= /=
   *                             %= &amp;= |= ^= &lt;&lt;= &gt;&gt;=)
   *   - method/field receiver:  $GroupTokens.push(g);
   *                             $TokenName.is_empty()
   *   - index receiver:         $ids[0] = ...;
   *   - &amp;mut place:            &amp;mut $TOKEN
   * Comparisons and ranges still clone: $a == $b, $a =&gt; ...,
   * $lo..$hi. An explicit $TOKEN.clone() in an action keeps
   * working (receiver case) but is no longer needed.
   *
   * Limits: the lookahead is lexical, not a Rust parse. A
   * place use the rule does not recognize -- destructuring
   * ($$, x) = ..., *$ptr = ..., a field chain ending in an
   * assignment through a method call -- gets a clone and
   * will not compile; bind a local first in those cases.
   * Lexer actions are unaffected: $v and friends expand
   * through lexerDollar, not here.
   */
  private boolean cloneDollarReference(Lexer lexer, StringBuilder tail) {
    if (tail.toString().endsWith("&mut")) {
      return false;
    }
    List<Character> peeked = new ArrayList<>();
    char c = lexer.getCurrentCharacter();
    peeked.add(c);
    while ((c == ' ' || c == '\t' || c == '\n' || c == '\r') && c != 0) {
      c = lexer.getNextCharacter();
      peeked.add(c);
    }
    char first = c;
    char second = 0;
    char third = 0;
    if (first != 0) {
      second = lexer.getNextCharacter();
      peeked.add(second);
    }
    if (second != 0) {
      third = lexer.getNextCharacter();
      peeked.add(third);
    }
    for (int i = peeked.size() - 1; i >= 0; i--) {
      lexer.ungetChar(peeked.get(i));
    }
    lexer.getNextCharacter();

    switch (first) {
      case '.': // receiver, unless a range: $lo..$hi, $lo..=$hi
        return second == '.';
      case '[': // index receiver: $ids[0]
        return false;
      case '=': // assignment, unless == or =>
        return second == '=' || second == '>';
      case '+':
      case '-':
      case '*':
      case '/':
      case '%':
      case '&':
      case '|':
      case '^':
        return second != '='; // compound assignment
      case '<':
      case '>':
        // <<= and >>= are assignments; <=, >=, <<, >> clone.
        return !(second == first && third == '=');
      default:
        return true;
    }
  }

  @Override
  public void generateCodeGeneratorHeader() {
    environment.output.printf("\n");
    indent(environment.output, 0);
    environment.output.printf("// Code Generator\n");
    indent(environment.output, 0);
    environment.output.printf("const STACK_DEPTH: usize = 5000;\n\n");
    indent(environment.output, 0);
    environment.output.printf("impl Parser {\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("fn generate_code(&mut self, rule: i32) -> bool {\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("match rule {\n");
    environment.output.println();
  }

  @Override
  public void generateCodeGeneratorFooter() {
    indent(environment.output, environment.getIndent() + 1);
    // match must be exhaustive; rules without actions land here.
    environment.output.printf("_ => {}\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("}\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("true // OK\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("}\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("}\n");
  }

  @Override
  public void generateVoidCodeGenerator() {
    environment.output.printf("\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("// Code Generator\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const STACK_DEPTH: usize = 5000;\n\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("impl Parser {\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("fn generate_code(&mut self, _rule: i32) -> bool {\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("true\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("}\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("}\n\n");
  }

  @Override
  public void generateRecoveryTableHeader(int numberOfErrorTokens) {
        environment.output.printf("\n");
        indent(environment.output, environment.getIndent() - 2);
        environment.output.printf("const RECOVERS: usize = %d;\n\n", numberOfErrorTokens);

        indent(environment.output, environment.getIndent() - 2);
        environment.output.printf("// Contains token ids\n");
        indent(environment.output, environment.getIndent() - 2);
        if (numberOfErrorTokens != 0) {
          environment.output.printf("const RECOVER_TABLE: [i32; RECOVERS] = [\n");
        } else {
          environment.output.printf("const RECOVER_TABLE: [i32; 1] = [0];\n\n");
        }
  }

  @Override
  public boolean generateStructure(Lexer lexer) {
    int level;

    // %union / %class body is copied verbatim, as in Java, but the
    // wrapper is a struct: the body must be field declarations
    // (methods belong in an impl StackElement in the trailer).
    // Clone + Default are required by the Vec-based stack.
    environment.include.printf("\n");
    indent(environment.include, environment.getIndent() - 2);
    environment.include.printf("#[derive(Clone, Default)]\n");
    indent(environment.include, environment.getIndent() - 2);
    environment.include.printf("pub struct StackElement");
    level = 0;
    while (2 > 1) {
      if (lexer.getCurrentCharacter() == '\0') {
        environment.error(-1, "End of file processing '%%union'.");
        return false;
      }

      environment.include.print(lexer.getCurrentCharacter());
      switch (lexer.getCurrentCharacter()) {
        case '{':
          ++level;
          break;

        case '}':
          --level;
          if (level == 0) {
            environment.include.printf("\n\n");
            lexer.getNextCharacter();
            return true;
          }
        case '\n':
          indent(environment.include, environment.getIndent() - 2);
          break;
      }
      lexer.getNextCharacter();
    }
  }

  @Override
  public void generateErrorToken(int recoveryToken, ErrorToken id, boolean isLast) {
    indent(environment.output, environment.getIndent() - 1);
    if (!isLast) {
      environment.output.printf("%d, // %s : \"%s\"\n", recoveryToken, id.getName(), id.getFullName());
    } else {
      environment.output.printf("%d, // %s : \"%s\"\n", recoveryToken, id.getName(), id.getFullName());
      indent(environment.output, environment.getIndent());
      environment.output.printf("];\n\n");
    }
  }

  @Override
  public void generateTokensHeader(int terminals) {
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const TOKENS: usize = %d;\n\n", terminals);
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const TOKENS_TABLE: [i32; TOKENS] = [\n");
  }

  @Override
  public void generateToken(Terminal id, boolean isLast) {
    indent(environment.output, environment.getIndent() - 1);
    if (isLast) {
      environment.output.printf("%d, // %s (%s)\n", id.getToken(), id.getName(), id.getFullName());
      indent(environment.output, environment.getIndent() - 2);
      environment.output.printf("];\n\n");

    } else {
      environment.output.printf("%d, // %s (%s)\n", id.getToken(), id.getName(), id.getFullName());
    }
  }

  @Override
  public void generateTokenDefinitions() {
    indent(environment.include, environment.getIndent() - 2);
    environment.include.printf("// Token definitions\n");
    for (Terminal id : runtime.getTerminals()) {
      id.computeVariable();
      if (!id.getVariable().equals("_")) {
        indent(environment.include, environment.getIndent() - 2);
        environment.include.printf("pub const %s: i32 = %d;\n", id.getVariable(), id.getToken());
      }
    }
    environment.include.printf("\n");
    indent(environment.include, environment.getIndent() - 2);
    environment.include.printf("pub struct TokenDef {\n");
    indent(environment.include, environment.getIndent() - 1);
    environment.include.printf("pub token: i32,\n");
    indent(environment.include, environment.getIndent() - 1);
    environment.include.printf("pub name: &'static str,\n");
    indent(environment.include, environment.getIndent() - 1);
    environment.include.printf("pub full_name: &'static str,\n");
    indent(environment.include, environment.getIndent() - 1);
    environment.include.printf("pub reserved: bool,\n");
    indent(environment.include, environment.getIndent() - 2);
    environment.include.printf("}\n\n");
    indent(environment.include, environment.getIndent() - 2);
    environment.include.printf("const TOKEN_DEFS: [TokenDef; %d] = [\n", runtime.getTerminals().size());
    for (Terminal id : runtime.getTerminals()) {
      indent(environment.include, environment.getIndent() - 1);
      if (!id.getVariable().equals("_")) {
        environment.include.printf("TokenDef { name: \"%s\", full_name: \"%s\", token: %d, reserved: true },\n", id.getVariable(), escapeDoubleQuotes(id.getFullName()), id.getToken());
      } else {
        environment.include.printf("TokenDef { name: \"%s\", full_name: \"%s\", token: %d, reserved: false },\n", escapeDoubleQuotes(id.getName()), escapeDoubleQuotes(id.getFullName()), id.getToken());
      }
    }
    indent(environment.include, environment.getIndent() - 2);
    environment.include.printf("];\n\n");
  }

  @Override
  public void printCodeHeader() {
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const FINAL: usize = %d;\n", runtime.getStates().length);
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const SYMBS: usize = %d;\n\n", runtime.getTerminals().size() + runtime.getNonTerminals().size() - 1);
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const ACCEPT: i32 = i32::MAX;\n\n");
    if (environment.isPacked() == false) {
      indent(environment.output, environment.getIndent() - 2);
      environment.output.printf("// Parsing Table\n");
      indent(environment.output, environment.getIndent() - 2);
      // Row length is SYMBS (terminals + non-terminals - 1); the
      // header comment below lists the columns in the same order.
      environment.output.printf("const PARSING_TABLE: [[i32; SYMBS]; FINAL] = [\n");
      indent(environment.output, environment.getIndent() - 2);
      environment.output.print("    //          ");
      for (Terminal t : runtime.getTerminals()) {
        String name = getShortSymbolName(t);
        environment.output.printf("%6s ", name);
      }
      for (NonTerminal nt : runtime.getNonTerminals()) {
        if (nt == runtime.getRoot()) {
          continue;
        }
        String name = getShortSymbolName(nt);
        environment.output.printf("%6s ", name);
      }
      environment.output.println();
    }
  }

  @Override
  public void printParserErrors() {
    if (environment.isPacked() == true) {
      return;
    }
    environment.output.printf("//\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("// Parsing Errors\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const PARSING_ERROR: [i32; FINAL] = [\n");
    int i = 0;
    for (State I : runtime.getStates()) {
      indent(environment.output, environment.getIndent() - 1);
      if (i == runtime.getStates().length - 1) {
        environment.output.printf("/* %6d */ %s, // %s\n", i, I.getMessage(), getErrorMessage(I));
        indent(environment.output, environment.getIndent() - 2);
        environment.output.printf("];\n");
      } else {
        environment.output.printf("/* %6d */ %s, // %s\n", i, I.getMessage(), getErrorMessage(I));
      }
      i++;
    }
  }

  @Override
  public void printTableRow(int symbolCounter, int[] parserLine, int stateNumber) {
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("/*%6d*/ [", stateNumber);
    int index;
    for (int column = index = 0; index <= symbolCounter; ++index) {
      // If this column does not fit, cut with \n
      if ((column + 1) * 5 + 5 > environment.getMargin()) {
        environment.output.printf("\n     ");
        column = 0;
      }
      column++;
      if (parserLine[index] == Integer.MAX_VALUE) {
        environment.output.print("ACCEPT");
      } else {
        environment.output.printf("%6d", parserLine[index]);
      }
      if (index < symbolCounter) {
        environment.output.printf(",");
      }
    }
    if (stateNumber == runtime.getStates().length - 1) {
      environment.output.printf("],\n");
      indent(environment.output, environment.getIndent() - 2);
      environment.output.printf("];\n");
    } else {
      environment.output.printf("],\n");
    }
  }

  @Override
  public void printParsingTableHeader() {
    environment.output.printf("\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("// Parsing table\n");
    indent(environment.output, environment.getIndent() - 1);
    // Called Parser in Java; renamed because Parser is the runtime.
    environment.output.printf("struct ParserState {\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("position: i32,\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("defa: i32,\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("elements: i32,\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("msg: i32,\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("}\n\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("const PARSING_TABLE: [ParserState; FINAL] = [\n");
  }

  @Override
  public void printPackedState(int stateNumber) {
    indent(environment.output, environment.getIndent());
    environment.output.printf("ParserState { position: %d, defa: %d, elements: %d, msg: %d },",
        runtime.getStates()[stateNumber].getPosition(),
        runtime.getStates()[stateNumber].getDefaultValue(), runtime.getStates()[stateNumber].getActionSize(),
        runtime.getStates()[stateNumber].getMessage());
    if (stateNumber == runtime.getStates().length - 1) {
      environment.output.printf("\n");
      indent(environment.output, environment.getIndent() - 1);
      environment.output.printf("];\n");
    } else {
      environment.output.printf("\n");
    }
  }

  @Override
  public void printErrorTableHeader() {
    environment.output.printf("\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("// Error Messages\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const ERROR_TABLE: [&str; %d] = [\n", runtime.getErrorMessages().size());
  }

  @Override
  public void printErrorEntry(int error) {
    indent(environment.output, environment.getIndent() - 1);
    String errorMessage = runtime.getErrorMessages().get(error);
    if (environment.bundle == null) {
      environment.output.printf("/* %6d */ \"%s\"", error, escapeDoubleQuotes(errorMessage));
    } else {
      // Rust has no resource bundles; keep the key as the string,
      // as Java does, and still write the .properties entry.
      environment.output.printf("\"%s.error%07d\" /* %d - %s */", environment.getBundleName(), error, error, errorMessage);
      environment.bundle.printf("%s.error%07d=%s\n", environment.getBundleName(), error, errorMessage);
    }

    if (error == runtime.getErrorMessages().size() - 1) {
      environment.output.printf(",\n");
    } else {
      environment.output.printf(",\n");
    }
  }

  @Override
  public void printErrorFooter() {
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("];\n");
  }

  @Override
  public void printActionHeader() {
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("// Action table\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("struct Action {\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("symbol: i32,\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("state: i32,\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("}\n\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("const ACTIONS: usize = %d;\n\n", runtime.getNumberOfActions());
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("const ACTION_TABLE: [Action; ACTIONS] = [\n");
  }

  @Override
  public void printAction(int action, Action anAction) {
    indent(environment.output, environment.getIndent());
    environment.output.printf("Action { symbol: %d, state: %d },", anAction.getSymbol().getToken(), anAction.getStateNumber());
    if (action == runtime.getNumberOfActions() - 1) {
      environment.output.printf("\n");
      indent(environment.output, environment.getIndent() - 1);
      environment.output.printf("];\n");
    } else {
      environment.output.printf("\n");
    }
  }

  @Override
  public void printGoToTableHeader() {
    environment.output.printf("\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("// Goto table\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("struct Goto {\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("origin: i32,\n");
    indent(environment.output, environment.getIndent());
    environment.output.printf("destination: i32,\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("}\n\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("const NUM_GOTOS: usize = %d;\n", runtime.getNumberOfGoTos());
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("const GOTO_TABLE: [Goto; NUM_GOTOS] = [\n");
  }

  @Override
  public void printGoTo(int gotoIndex, GoTo pGoto) {
    indent(environment.output, environment.getIndent());
    environment.output.printf("Goto { origin: %d, destination: %d },", pGoto.getOrigin(), pGoto.getDestination());
    if (gotoIndex == runtime.getNumberOfGoTos() - 1) {
      environment.output.printf("\n");
      indent(environment.output, environment.getIndent() - 1);
      environment.output.printf("];\n");
    } else {
      environment.output.printf("\n");
    }
  }

  @Override
  public void printMissingSkeleton(String filename) {
    environment.output.println("  // missing internal skeleton " + filename);
  }

  @Override
  public void printGrammarTable() {
    environment.output.printf("\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("// symbols and reductions table\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("struct Grammar {\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("symbol: i32,\n");
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("reductions: i32,\n");
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("}\n\n");
    int numberOfRules = runtime.getRules().size();
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const GRAMMAR_TABLE: [Grammar; %d] = [\n", numberOfRules);
    int index = 0;
    for (Rule stx : runtime.getRules()) {
      int itemSize = stx.getItems().size();
      indent(environment.output, environment.getIndent() - 1);
      environment.output.printf("/*Rule %6d */ Grammar { symbol: %6d, reductions: %6d },", stx.getRulenum(),
          environment.isPacked() ? stx.getLeftHand().getToken() : stx.getLeftHandId(), itemSize);
      if (++index == numberOfRules) {
        environment.output.printf("\n");
        indent(environment.output, environment.getIndent() - 2);
        environment.output.printf("];\n\n");
      } else {
        environment.output.printf("\n");
      }
    }
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const NON_TERMINALS: usize = %d;\n", runtime.getNonTerminals().size());
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const NON_TERMINALS_TABLE: [i32; NON_TERMINALS] = [\n");
    int i = 1;
    for (NonTerminal id : runtime.getNonTerminals()) {
      indent(environment.output, environment.getIndent() - 1);
      if (i == runtime.getNonTerminals().size()) {
        environment.output.printf("%d, // %s\n", environment.isPacked()?id.getToken():id.getId(), id.getName());
        indent(environment.output, environment.getIndent() - 2);
        environment.output.printf("];\n\n");
      } else {
        environment.output.printf("%d, // %s\n", environment.isPacked()?id.getToken():id.getId(), id.getName());
      }
      i++;
    }
    if (!runtime.isStackTypeDefined()) {
      environment.output.printf("\n");
      indent(environment.output, environment.getIndent() - 1);
      environment.output.printf("#[derive(Clone, Default)]\n");
      indent(environment.output, environment.getIndent() - 1);
      environment.output.printf("pub struct StackElement {\n");
      indent(environment.output, environment.getIndent() - 1);
      environment.output.printf("}\n\n");
    }
  }

  @Override
  public void generateEdgeHeader(int size) {
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const EDGES: usize = %d;\n\n", size);
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const EDGE_TABLE: [i32; EDGES] = [\n");
  }

  @Override
  public void generateVertexHeader(int size) {
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const VERTICES: usize = %d;\n\n", size);
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("const VERTEX_TABLE: [i32; VERTICES] = [\n");
  }

  @Override
  public void generateIntArrayRow(int i, String comment, int index, int maxSize) {
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("%5d,%s\n", i, comment == null ? "": " // " + comment);
  }

  @Override
  public void generateIntArrayComment(String comment) {
    indent(environment.output, environment.getIndent() - 1);
    environment.output.printf("%s\n",  comment == null ? "": "// " + comment);
  }

  @Override
  public void generateIntArrayFooter() {
    indent(environment.output, environment.getIndent() - 2);
    environment.output.printf("];\n\n");
  }

  @Override
  public void generateRegexMatch(FormattingPrintStream output, int dfaNode) {
    indent(output, environment.getIndent() - 1);
    output.printf("if self.matches_regex(%d) {", dfaNode);
  }

  @Override
  public void generateRegexReturn(FormattingPrintStream output, Terminal token) {
    output.printf("\n");
    indent(output, environment.getIndent());
    output.printf("return %s;\n", token.getName());
  }

  @Override
  public void generateRegexEnd(FormattingPrintStream output) {
    indent(output, environment.getIndent() - 1);
    output.printf("}\n\n");
  }
}
