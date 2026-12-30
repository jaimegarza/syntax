//
// Begin of Skeleton
//

/* ****************************************************************
  Rust Skeleton Parser for packed tables

  This is not a sample program, but rather the parser skeleton
  to be included in the generated code.
  Modify at your own risk.

  Copyright (c), 1985-2016, 2026, 2027 Jaime Garza
***************************************************************** */

pub const ERROR_FAIL: i32 = 0;
pub const ERROR_RE_ATTEMPT: i32 = 1;

/// The generated parser. UserState is the user's own state type,
/// defined in the grammar's declaration block, supplied to Parser::new
/// and reachable from rule actions and lexer code as self.user.
/// The hooks get_next_char, unget_char and parser_error are
/// inherent methods the user adds in the grammar trailer in
/// another impl Parser block (Java's class methods, split in two).
pub struct Parser {
    pub user: UserState,
    parser_element_mode: i32,
    current_char: char,
    recognized: String,
    lexical_value: StackElement,
    stack: Vec<StackElement>,
    stack_top: i32,
    state_stack: Vec<i32>,
    state: i32,
    lexical_token: i32,
    error_count: i32,
    error_flag: i32,
    verbose: bool,
    edge_index: usize,
}

impl Parser {

    pub fn new(user: UserState) -> Self {
        Parser {
            user,
            parser_element_mode: DEFAULT_LEXER_MODE,
            current_char: '\0',
            recognized: String::new(),
            lexical_value: StackElement::default(),
            stack: vec![StackElement::default(); STACK_DEPTH],
            stack_top: 0,
            state_stack: vec![0; STACK_DEPTH],
            state: 0,
            lexical_token: 0,
            error_count: 0,
            error_flag: 0,
            verbose: false,
            edge_index: 0,
        }
    }

    /// Change the verbose flag
    pub fn set_verbose(&mut self, verbose: bool) {
        self.verbose = verbose;
    }

    /// Obtain the verbose flag
    pub fn is_verbose(&self) -> bool {
        self.verbose
    }

    /*
     * ==========================================================
     *                  Regular Expressions
     * ==========================================================
     */

    /// checks one transition
    fn matches_whole_transition(&mut self) -> bool {
        let mut transition_size = EDGE_TABLE[self.edge_index];
        self.edge_index += 1;
        let mut negate = false;
        if transition_size < 0 {
            negate = true;
            transition_size = -transition_size;
        }

        let mut matches_transition = false;
        if transition_size == 0 {
            // ANY match
            matches_transition = self.current_char != '\0';
        } else {
            // all elements of one transition
            for _ in 0..transition_size {
                let range_start = EDGE_TABLE[self.edge_index];
                self.edge_index += 1;
                let range_end = EDGE_TABLE[self.edge_index];
                self.edge_index += 1;
                if self.current_char as i32 >= range_start
                    && self.current_char as i32 <= range_end
                {
                    matches_transition = true;
                    // no break since the new vertex is at the end using edge_index
                }
            }
        }
        if negate {
            matches_transition = !matches_transition;
        }
        if self.current_char == '\0' {
            false
        } else {
            matches_transition
        }
    }

    /// tries to match a regular expression
    fn matches_regex(&mut self, vertex: i32) -> bool {
        let mut vertex = vertex;
        self.recognized = String::new();

        loop {
            let mut accept = false;
            self.edge_index = VERTEX_TABLE[vertex as usize] as usize;
            if (self.edge_index as i32) < 0 {
                accept = true;
                self.edge_index = (-(self.edge_index as i32)) as usize;
            }
            let num_transitions = EDGE_TABLE[self.edge_index];
            self.edge_index += 1;
            let mut matched_one_transition = false;
            for _ in 0..num_transitions {
                // each transition
                let new_vertex = EDGE_TABLE[self.edge_index];
                self.edge_index += 1;
                if self.matches_whole_transition() {
                    self.recognized.push(self.current_char);
                    self.current_char = self.get_next_char(false);
                    vertex = new_vertex;
                    matched_one_transition = true;
                    break; // found a matching transition. new vertex
                }
            }
            if !matched_one_transition {
                if accept {
                    return true;
                } else {
                    // backtrack characters
                    let recognized: Vec<char> = self.recognized.chars().collect();
                    for i in (0..recognized.len()).rev() {
                        self.unget_char(self.current_char);
                        self.current_char = recognized[i];
                    }
                    return false;
                }
            }
        }
    }

    /// This routine maps a state and a token to a new state on the action table
    fn parser_action(&self, state: i32, symbol: i32) -> i32 {
        let position = PARSING_TABLE[state as usize].position;
        // Look in actions if there is a transaction with the token
        for i in 0..PARSING_TABLE[state as usize].elements {
            if ACTION_TABLE[(position + i) as usize].symbol == symbol {
                return ACTION_TABLE[(position + i) as usize].state;
            }
        }
        // otherwise
        PARSING_TABLE[state as usize].defa
    }

    /// This routine maps a origin state to a destination state
    /// using the position in the goto table
    fn parser_goto(&self, state: i32, position: i32) -> i32 {
        let mut position = position;
        // Search in gotos if there is a state transition
        while GOTO_TABLE[position as usize].origin != -1 {
            if GOTO_TABLE[position as usize].origin == state {
                return GOTO_TABLE[position as usize].destination;
            }
            position += 1;
        }
        // default
        GOTO_TABLE[position as usize].destination
    }

    /// This routine prints the contents of the parsing stack
    fn parser_print_stack(&self) {
        println!("States: [");
        for i in (0..=self.stack_top).rev() {
            print!("  {}", self.state_stack[i as usize]);
            if i == self.stack_top {
                println!("<--Top Of Stack ({})", self.stack_top);
            } else {
                println!();
            }
        }
        println!("]");
        // Java prints the values via StackElement.toString(); the
        // Rust StackElement is not required to implement Debug, so
        // only the depth is shown. Derive Debug on StackElement and
        // print self.stack here if you want the values.
        println!("Values: [{} elements]", self.stack_top + 1);
    }

    /// Does a shift operation. Puts a new state on the top of the stack
    /// Returns 1 if OK
    fn parser_shift(&mut self, sym: i32, state: i32) -> i32 {
        if self.stack_top >= STACK_DEPTH as i32 - 1 {
            return 0;
        }
        self.stack_top += 1;
        self.state_stack[self.stack_top as usize] = state;
        self.stack[self.stack_top as usize] = self.lexical_value.clone();
        self.state = state;
        if self.is_verbose() {
            println!("Shift to {} with {}", state, sym);
            self.parser_print_stack();
        }
        1
    }

    /// Recognizes a rule and removes all its elements from the stack
    /// Returns 1 if OK
    fn parser_reduce(&mut self, sym: i32, rule: i32) -> i32 {
        if self.is_verbose() {
            println!("Reduce on rule {} with symbol {}", rule, sym);
        }
        if !self.generate_code(rule) {
            return 0;
        }
        self.stack_top -= GRAMMAR_TABLE[rule as usize].reductions;
        let goto_state = self.parser_goto(
            self.state_stack[self.stack_top as usize],
            GRAMMAR_TABLE[rule as usize].symbol,
        );
        self.state_stack[(self.stack_top + 1) as usize] = goto_state;
        self.stack_top += 1;
        self.state = self.state_stack[self.stack_top as usize];
        if self.is_verbose() {
            self.parser_print_stack();
        }
        1
    }

    /// Get the error message for a state
    fn get_error_message(&self) -> String {
        let msg_index = PARSING_TABLE[self.state as usize].msg;
        let s = if msg_index >= 0 {
            ERROR_TABLE[msg_index as usize].to_string()
        } else {
            format!(
                "Syntax error on state {} with token {}",
                self.state,
                self.get_token_name(self.lexical_token)
            )
        };

        let mut i = self.stack_top;
        while i > 0 {
            let st = self.state_stack[i as usize];
            for j in 0..RECOVERS {
                if RECOVER_TABLE[j] > 0 && self.parser_action(st, RECOVER_TABLE[j]) > 0 {
                    let message = self.get_token_full_name(RECOVER_TABLE[j]);
                    return message.replace("$m", &s);
                }
            }
            i -= 1;
        }
        s
    }

    /// Recover from a syntax error removing stack states/symbols, and
    /// removing input tokens. The array RECOVER_TABLE contains the
    /// tokens that bound the error
    /// Returns 1 if OK
    fn parser_recover(&mut self) -> i32 {
        // Java falls through cases 0 -> 1/2; Rust match has no
        // fallthrough, so the first-error reporting is done up front
        // and the shared recovery body follows.
        if self.error_flag == 0 {
            // 1st error
            let message = self.get_error_message();
            if self.parser_error(self.state, self.lexical_token, self.stack_top, &message) == 0 {
                return 0;
            }
            self.error_count += 1;
        }
        if self.error_flag <= 2 {
            // three attempts are made before dropping the current token
            self.error_flag = 3; // Remove token
            while self.stack_top > 0 {
                // Look if the state on the stack's top has a transition
                // with one of the recovering elements in RECOVER_TABLE
                for i in 0..RECOVERS {
                    let action = self.parser_action(self.state, RECOVER_TABLE[i]);
                    if action > 0 {
                        // valid shift
                        return self.parser_shift(RECOVER_TABLE[i], action);
                    }
                }
                if self.is_verbose() {
                    println!(
                        "Recuperate removing state {} and going to state {}",
                        self.state,
                        self.state_stack[(self.stack_top - 1) as usize]
                    );
                }
                self.stack_top -= 1;
                self.state = self.state_stack[self.stack_top as usize];
            }
            self.stack_top = 0;
            return 0;
        }
        // error_flag == 3: I need to drop the current token
        if self.is_verbose() {
            println!("Recuperate removing symbol {}", self.lexical_token);
        }
        if self.lexical_token == 0 {
            // end of file
            return 0;
        }
        self.lexical_token = self.parser_element(false);
        1
    }

    /// Main parser routine, uses Shift, Reduce and Recover
    /// Returns 1 if parsed
    pub fn parse(&mut self) -> i32 {
        self.stack_top = 0;
        self.state_stack[0] = 0;
        self.stack[0] = StackElement::default();
        self.lexical_token = self.parser_element(true);
        self.state = 0;
        self.error_flag = 0;
        self.error_count = 0;

        if self.is_verbose() {
            println!("Starting to parse");
            self.parser_print_stack();
        }

        loop {
            let action = self.parser_action(self.state, self.lexical_token);
            if action == ACCEPT {
                if self.is_verbose() {
                    println!("Program Accepted");
                }
                return 1;
            }
            if action > 0 {
                if self.parser_shift(self.lexical_token, action) == 0 {
                    return 0;
                }
                self.lexical_token = self.parser_element(false);
                if self.error_flag > 0 {
                    self.error_flag -= 1; // properly recovering from error
                }
            } else if action < 0 {
                if self.parser_reduce(self.lexical_token, -action) == 0 {
                    if self.error_flag == -1 {
                        if self.parser_recover() == 0 {
                            return 0;
                        }
                    } else {
                        return 0;
                    }
                }
            } else if self.parser_recover() == 0 {
                return 0;
            }
        }
    }

    /// The current lexical value at the top of the stack, if any.
    /// Java returns stack[stackTop], which may be null; here the
    /// bottom slot holds a default StackElement, so None is
    /// returned only before anything has been shifted.
    pub fn result(&self) -> Option<&StackElement> {
        if self.stack_top > 0 {
            Some(&self.stack[self.stack_top as usize])
        } else {
            None
        }
    }

    /// The name of a token, given the token number
    pub fn get_token_name(&self, token: i32) -> String {
        for def in TOKEN_DEFS.iter() {
            if def.token == token {
                return def.name.to_string();
            }
        }
        if token < 256 {
            format!("'{}'", char::from_u32(token as u32).unwrap_or('\0'))
        } else {
            "UNKNOWN TOKEN".to_string()
        }
    }

    /// The full name of a token, given the token number
    pub fn get_token_full_name(&self, token: i32) -> String {
        for def in TOKEN_DEFS.iter() {
            if def.token == token {
                return def.full_name.to_string();
            }
        }
        if token < 256 {
            format!("'{}'", char::from_u32(token as u32).unwrap_or('\0'))
        } else {
            "UNKNOWN TOKEN".to_string()
        }
    }

    /// The index of a token, given the token number
    pub fn get_token_index(&self, token: i32) -> i32 {
        for (i, def) in TOKEN_DEFS.iter().enumerate() {
            if def.token == token {
                return i as i32;
            }
        }
        -1
    }

    /// Perform a round of tokenization and dump the results
    pub fn dump_tokens(&mut self) {
        self.lexical_token = self.parser_element(true);
        while self.lexical_token != 0 {
            println!(
                "Token: {}({})",
                self.get_token_name(self.lexical_token),
                self.lexical_token
            );
            self.lexical_token = self.parser_element(false);
        }
    }

    pub fn find_reserved_word(&self, word: &str) -> i32 {
        for def in TOKEN_DEFS.iter() {
            if def.reserved && def.name == word {
                return def.token;
            }
        }
        -1
    }

    pub fn find_reserved_word_ignore_case(&self, word: &str) -> i32 {
        for def in TOKEN_DEFS.iter() {
            if def.reserved && def.name.eq_ignore_ascii_case(word) {
                return def.token;
            }
        }
        -1
    }
}

//
// End of packed skeleton for Rust
//
