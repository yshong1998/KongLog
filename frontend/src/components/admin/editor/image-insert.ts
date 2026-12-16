/* 올린 이미지를 본문에 넣을 때 쓰는 계산. */

/**
 * 본문에 넣을 마크다운. 대체 텍스트는 확장자를 뺀 파일 이름이다.
 * 파일 이름에 든 마크다운 기호는 앞에 \를 붙여서 글자 그대로 읽히게 한다.
 */
export function imageMarkdown(fileName: string, url: string): string {
  const alt = fileName
    .replace(/\.[^.]*$/, "")
    // 맥은 파일 이름의 한글을 자음과 모음으로 풀어서 준다. 한 글자로 합친다.
    .normalize("NFC")
    .replace(/[\\`*[\]<]/g, "\\$&");
  return `![${alt}](${url})`;
}

/**
 * 본문이 before에서 after로 바뀌었을 때, before의 position이 after의 어디인지 찾는다.
 * 올리는 동안 본문을 더 써도 이미지가 처음 자리에 들어가게 한다.
 * - 자리보다 앞이 바뀌었으면 그만큼 밀거나 당긴다.
 * - 바로 그 자리에서 이어 썼으면 움직이지 않는다. 이미지가 이어 쓴 글 앞에 들어간다.
 * - 자리를 포함한 글이 지워졌으면 지워진 곳의 처음이다.
 *
 * caret은 바뀐 뒤의 커서 위치다. 같은 글자가 이어진 곳(빈 줄 여러 개)에서는 두 글만 견줘서는 어디에 넣었는지
 * 알 수 없어서, 커서로 가린다.
 */
export function shiftPosition(
  position: number,
  before: string,
  after: string,
  caret: number,
): number {
  const shorter = Math.min(before.length, after.length);
  let start = 0;
  while (start < shorter && before[start] === after[start]) {
    start++;
  }
  let tail = 0;
  while (
    tail < shorter - start &&
    before[before.length - 1 - tail] === after[after.length - 1 - tail]
  ) {
    tail++;
  }
  let end = before.length - tail;

  // 글을 쓰거나 지운 뒤의 커서는 바뀐 곳의 끝에 있다. 바뀐 길이가 같으면 커서로 찾은 곳이 맞다.
  const caretEnd = before.length - (after.length - caret);
  const caretStart = Math.min(start, caret, caretEnd);
  if (
    caretEnd >= 0 &&
    caretEnd - caretStart === end - start &&
    before.endsWith(after.slice(caret))
  ) {
    start = caretStart;
    end = caretEnd;
  }

  if (position <= start) {
    return position;
  }
  return position >= end ? position + after.length - before.length : start;
}
