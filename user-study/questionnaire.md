# User Study Questionnaire

The questionnaire is based on scenario S7 of the case study (two branches that mix structural
changes, non-conflicting edits of the same element, and one genuine conflict). It consists of
three rounds. Participants answered round 1 without knowing the metrics, were introduced to the
metrics before round 2, and were shown the actual metric values before round 3.

## Round 1: Propagation Extent

*Estimate the extent of the change propagation without knowing the metrics or their values.*

### Demographics

1. What is your role regarding Vitruvius?
   - [ ] I am not involved in Vitruvius
   - [ ] I am a researcher that uses Vitruvius
   - [ ] I am a member of the Vitruvius developer team
2. How long have you been using versioning tools like Git?
   - [ ] No experience
   - [ ] 2 years or less
   - [ ] 2 to 5 years
   - [ ] More than 5 years
3. How familiar are you with software metrics or mining-software-repositories research in
   general? (1 = never heard of it, 5 = expert user)

### Estimate the propagation

4. Before merging it into the main branch, how extensive do you expect the propagation of
   Branch A's changes to be, compared to the system's size? (1 = very limited, 5 = very extensive)
5. Before merging it into the main branch, how extensive do you expect the propagation of
   Branch B's changes to be, compared to the system's size? (1 = very limited, 5 = very extensive)
6. Branch A has been merged into main. What do you expect when merging Branch B into main?
   - [ ] Succeeds automatically
   - [ ] Requires manual conflict resolution
   - [ ] Not sure
7. Explain your choice for the previous question.
8. How confident are you in your estimates above? (1 = pure guess, 5 = very confident)

## Round 2: Metric Value Estimation

*Estimate the values of the introduced metrics. For each metric, give your best estimate for
Branch A and Branch B.*

### Basic metrics

- File Change Size (A / B)
- Element Change Size (A / B)
- Element Change Operation Count (A / B)

### Propagation behaviour metrics

- Original and Consequential Change Count (A / B)
- Propagation Depth (A / B)

### Merge conflict metrics (for the merge attempt of Branch B)

- Semantic Conflict Count
- Conflict Density

### Self-assessment

- How confident are you in your estimates above? (1 = pure guess, 5 = very confident)
- How difficult was it to estimate these values? (1 = very easy, 5 = very difficult)

## Round 3: Evaluation

*Evaluate the usefulness and interpretability of the metrics after their values have been
revealed.*

### Usefulness (1 = strongly disagree, 5 = strongly agree)

1. The metrics would help me identify potential risks in a project.
2. The metrics provide information that would be useful in my daily development work.
3. The metrics will help me understand the overall state of a branching process.
4. The metrics in the Basic Metrics category are supportive for understanding change activity
   or making a decision.
5. The metrics in the Propagation Behaviour category are supportive for understanding change
   activity or making a decision.
6. The metrics in the Merge Conflict Metrics category are supportive for understanding change
   activity or making a decision.
7. The metrics give me a better basis for assessing change activity than my current approach.

### Interpretability (1 = strongly disagree, 5 = strongly agree)

1. The meanings of the metrics are easy to understand.
2. I could explain what the metrics indicate about a change in a project.
3. The relationship between the different metrics within a group (Basic, Propagation
   Behaviour, Merge Conflict) is clear to me.

### Open questions

1. Were there any metrics you expected to see but didn't? If so, which, and why would they help?
2. Did anything about the metrics or their presentation confuse you or seem misleading?
3. Any other feedback on the tool or the metrics?
