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
package me.jaimegarza.syntax.code;

import java.util.ListResourceBundle;

/**
 * Fragments of code to be used for code generation
package me.jaimegarza.syntax.code;

import java.util.ListResourceBundle;

/**
 * Fragments of code to be used for code generation
 * when the language is Rust.
 *
 * Loaded by ResourceBundle because getLanguageCode() is "rust",
 * exactly as Fragments_java is loaded for "java". Without this
 * class, Environment.setLanguage() would fail to find the bundle.
 *
 * Please be advised that {1} is interpreted to be the
 * indentation string required.  Always.  This is a
 * contract.
 *
 * @author jaimegarza@gmail.com
 *
 */
public class Fragments_rust extends ListResourceBundle {

  @Override
  protected Object[][] getContents() {
    return contents;
  }

  /**
   * The fragments. Field access goes through self, and the stack
   * is a Vec indexed by stack_top, so {0} keeps the Java shape:
   * "", "+1", "-2", ... cast to usize for indexing.
   */
  Object[] contents [] = {
      {Fragments.HELLO,"Rello Rorld"}, // keep, for unit testing
      {Fragments.STXSTACK, "self.stack[(self.stack_top{0}) as usize]"},
      {Fragments.CURRENT_CHAR, "self.current_char"},
      {Fragments.LEXICAL_VALUE, "self.lexical_value"},
      {Fragments.GETC, "self.current_char = self.get_next_char(false)"},
      {Fragments.RETURN_VALUE, "return {1}"},
      {Fragments.LEXER_MODE, "self.parser_element_mode"},
      {Fragments.TOKEN, "{0}"},
      {Fragments.RECOGNIZED, "self.recognized"},
      {Fragments.LEXER_FUNCTION_NAME, "self.parser_element_{0}()"},
      {Fragments.RETURN, "return {0}"}
  };

}
